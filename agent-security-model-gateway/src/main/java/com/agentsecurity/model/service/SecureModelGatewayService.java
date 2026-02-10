package com.agentsecurity.model.service;

import com.agentsecurity.common.audit.AuditEvent;
import com.agentsecurity.common.audit.AuditEventType;
import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.model.ModelRequest;
import com.agentsecurity.common.model.ModelResponse;
import com.agentsecurity.common.policy.DecisionAction;
import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyDecision;
import com.agentsecurity.common.policy.PolicyPhase;
import com.agentsecurity.model.client.ModelProviderClient;
import com.agentsecurity.policy.engine.PolicyEngine;
import com.agentsecurity.storage.api.AuditEventStore;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

public class SecureModelGatewayService {

    private static final Pattern SECRET_PATTERN = Pattern.compile("(sk-[A-Za-z0-9]{10,})|(AKIA[0-9A-Z]{16})");
    private static final Logger LOGGER = Logger.getLogger(SecureModelGatewayService.class.getName());

    private final PolicyEngine policyEngine;
    private final AuditEventStore auditEventStore;
    private final ModelProviderClient modelProviderClient;
    private final ExecutorService executorService;
    private final Duration timeout;

    public SecureModelGatewayService(PolicyEngine policyEngine,
                                     AuditEventStore auditEventStore,
                                     ModelProviderClient modelProviderClient,
                                     ExecutorService executorService,
                                     Duration timeout) {
        this.policyEngine = policyEngine;
        this.auditEventStore = auditEventStore;
        this.modelProviderClient = modelProviderClient;
        this.executorService = executorService;
        this.timeout = timeout == null ? Duration.ofSeconds(8) : timeout;
    }

    public ModelGatewayResult process(ModelRequest request, TraceContext traceContext) {
        PolicyContext requestContext = PolicyContext.of(
                traceContext,
                PolicyPhase.MODEL_REQUEST,
                "model-request",
                Map.of(
                        "model", request.model(),
                        "prompt", request.flattenedPrompt(),
                        "metadata", request.metadata()
                )
        );

        PolicyDecision requestDecision = policyEngine.evaluate(requestContext);
        appendPolicyEvent(traceContext.traceId(), requestContext, requestDecision);
        if (requestDecision.action() == DecisionAction.BLOCK) {
            ModelResponse blocked = new ModelResponse("Request blocked by policy", null, "blocked", Map.of("reason", requestDecision.reason()));
            auditEventStore.append(AuditEvent.of(traceContext.traceId(), AuditEventType.MODEL_BLOCKED, "model-gateway", Map.of("decision", requestDecision)));
            return new ModelGatewayResult(traceContext.traceId(), requestDecision, blocked);
        }
        if (requestDecision.action() == DecisionAction.ASK_USER) {
            ModelResponse confirmation = new ModelResponse(
                    "High-risk request requires confirmation",
                    null,
                    "requires_confirmation",
                    Map.of("reason", requestDecision.reason())
            );
            auditEventStore.append(AuditEvent.of(traceContext.traceId(), AuditEventType.MODEL_BLOCKED, "model-gateway", Map.of("decision", requestDecision)));
            return new ModelGatewayResult(traceContext.traceId(), requestDecision, confirmation);
        }
        if (requestDecision.action() == DecisionAction.DEFER) {
            ModelResponse deferred = new ModelResponse(
                    "Request deferred by policy",
                    null,
                    "deferred",
                    Map.of("reason", requestDecision.reason())
            );
            auditEventStore.append(AuditEvent.of(traceContext.traceId(), AuditEventType.MODEL_BLOCKED, "model-gateway", Map.of("decision", requestDecision)));
            return new ModelGatewayResult(traceContext.traceId(), requestDecision, deferred);
        }

        ModelRequest sanitizedRequest = applyMaskIfNeeded(request, requestDecision);
        auditEventStore.append(AuditEvent.of(
                traceContext.traceId(),
                AuditEventType.MODEL_REQUEST,
                "model-gateway",
                Map.of("model", request.model(), "messageCount", request.messages().size())
        ));

        ModelResponse providerResponse = invokeDownstream(sanitizedRequest, traceContext.traceId());

        PolicyContext responseContext = PolicyContext.of(
                traceContext,
                PolicyPhase.MODEL_RESPONSE,
                "model-response",
                Map.of(
                        "content", providerResponse.content(),
                        "toolCalls", providerResponse.toolCalls().toString(),
                        "metadata", providerResponse.metadata()
                )
        );
        PolicyDecision responseDecision = policyEngine.evaluate(responseContext);
        appendPolicyEvent(traceContext.traceId(), responseContext, responseDecision);

        ModelResponse finalResponse = switch (responseDecision.action()) {
            case BLOCK -> new ModelResponse("Response blocked by policy", null, "blocked", Map.of("reason", responseDecision.reason()));
            case MASK -> new ModelResponse(maskSensitive(providerResponse.content()), providerResponse.toolCalls(), providerResponse.finishReason(), providerResponse.metadata());
            case ASK_USER -> new ModelResponse("Action requires user confirmation", providerResponse.toolCalls(), "requires_confirmation", Map.of("reason", responseDecision.reason()));
            case DEFER, ALLOW -> providerResponse;
        };

        auditEventStore.append(AuditEvent.of(
                traceContext.traceId(),
                responseDecision.action() == DecisionAction.BLOCK ? AuditEventType.MODEL_BLOCKED : AuditEventType.MODEL_RESPONSE,
                "model-gateway",
                Map.of("decision", responseDecision, "finishReason", finalResponse.finishReason())
        ));

        return new ModelGatewayResult(traceContext.traceId(), responseDecision, finalResponse);
    }

    private ModelRequest applyMaskIfNeeded(ModelRequest request, PolicyDecision decision) {
        if (decision.action() != DecisionAction.MASK) {
            return request;
        }
        var maskedMessages = request.messages().stream()
                .map(message -> new com.agentsecurity.common.model.ChatMessage(message.role(), maskSensitive(message.content())))
                .toList();
        return new ModelRequest(request.model(), maskedMessages, request.temperature(), request.maxTokens(), request.metadata());
    }

    private ModelResponse invokeDownstream(ModelRequest request, String traceId) {
        try {
            return CompletableFuture.supplyAsync(() -> modelProviderClient.chat(request), executorService)
                    .get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException timeoutException) {
            auditEventStore.append(AuditEvent.of(traceId, AuditEventType.MODEL_BLOCKED, "model-gateway", Map.of("reason", "model timeout")));
            LOGGER.warning(() -> "model upstream timeout, traceId=" + traceId);
            return new ModelResponse("Model timeout", null, "timeout", Map.of("error", "timeout"));
        } catch (Exception exception) {
            String errorMessage = sanitizeErrorMessage(exception.getMessage());
            auditEventStore.append(AuditEvent.of(traceId, AuditEventType.MODEL_BLOCKED, "model-gateway", Map.of("reason", "model error", "error", errorMessage)));
            LOGGER.log(Level.SEVERE, "model upstream invocation failed, traceId=" + traceId + ", error=" + errorMessage, exception);
            return new ModelResponse(
                    "Model invocation failed",
                    null,
                    "error",
                    Map.of(
                            "error", exception.getClass().getSimpleName(),
                            "errorMessage", errorMessage
                    )
            );
        }
    }

    private void appendPolicyEvent(String traceId, PolicyContext context, PolicyDecision decision) {
        if (decision.action() == DecisionAction.ALLOW) {
            return;
        }
        auditEventStore.append(AuditEvent.of(
                traceId,
                AuditEventType.POLICY_HIT,
                "policy-engine",
                Map.of(
                        "phase", context.phase().name(),
                        "action", decision.action().name(),
                        "riskScore", decision.riskScore(),
                        "reason", decision.reason(),
                        "details", decision.details()
                )
        ));
    }

    private String maskSensitive(String text) {
        return SECRET_PATTERN.matcher(text == null ? "" : text).replaceAll("***");
    }

    private String sanitizeErrorMessage(String message) {
        if (message == null || message.isBlank()) {
            return "unknown upstream error";
        }
        String masked = maskSensitive(message);
        if (masked.length() <= 300) {
            return masked;
        }
        return masked.substring(0, 300) + "...";
    }
}
