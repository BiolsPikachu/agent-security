package com.agentsecurity.tool.service;

import com.agentsecurity.common.audit.AuditEvent;
import com.agentsecurity.common.audit.AuditEventType;
import com.agentsecurity.common.policy.DecisionAction;
import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyDecision;
import com.agentsecurity.common.policy.PolicyPhase;
import com.agentsecurity.common.tool.ToolDefinition;
import com.agentsecurity.common.tool.ToolInvocationRequest;
import com.agentsecurity.common.tool.ToolInvocationResponse;
import com.agentsecurity.policy.engine.PolicyEngine;
import com.agentsecurity.storage.api.AuditEventStore;
import com.agentsecurity.storage.api.IdempotencyStore;
import com.agentsecurity.tool.client.ToolProviderClient;
import com.agentsecurity.tool.registry.ToolRegistryService;

import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

public class SecureToolGatewayService {

    private static final Pattern SECRET_PATTERN = Pattern.compile("(sk-[A-Za-z0-9]{10,})|(AKIA[0-9A-Z]{16})");
    private static final Set<String> RESERVED_CONFIRM_KEYS = Set.of("__confirm", "confirm", "confirmed");

    private final PolicyEngine policyEngine;
    private final AuditEventStore auditEventStore;
    private final IdempotencyStore idempotencyStore;
    private final ToolRegistryService toolRegistryService;
    private final ToolProviderClient toolProviderClient;
    private final ExecutorService executorService;

    public SecureToolGatewayService(PolicyEngine policyEngine,
                                    AuditEventStore auditEventStore,
                                    IdempotencyStore idempotencyStore,
                                    ToolRegistryService toolRegistryService,
                                    ToolProviderClient toolProviderClient,
                                    ExecutorService executorService) {
        this.policyEngine = policyEngine;
        this.auditEventStore = auditEventStore;
        this.idempotencyStore = idempotencyStore;
        this.toolRegistryService = toolRegistryService;
        this.toolProviderClient = toolProviderClient;
        this.executorService = executorService;
    }

    public ToolGatewayResult invoke(ToolInvocationRequest request) {
        var traceId = request.traceContext().traceId();
        Map<String, Object> sanitizedArguments = sanitizeArguments(request.arguments());
        boolean confirmed = isConfirmed(request.arguments());

        ToolDefinition definition = toolRegistryService.resolve(request.toolName())
                .orElse(null);
        if (definition == null) {
            ToolInvocationResponse response = ToolInvocationResponse.failure("tool_not_found", "tool definition not found", 0);
            auditEventStore.append(AuditEvent.of(traceId, AuditEventType.TOOL_BLOCKED, "tool-gateway", Map.of("reason", "tool not found", "toolName", request.toolName())));
            return new ToolGatewayResult(traceId, PolicyDecision.block(90, "tool not found", Map.of("toolName", request.toolName())), response);
        }

        if (!idempotencyStore.putIfAbsent(request.idempotencyKey(), Duration.ofMinutes(5))) {
            ToolInvocationResponse response = ToolInvocationResponse.failure("duplicate_call", "duplicated idempotency key", 0);
            auditEventStore.append(AuditEvent.of(traceId, AuditEventType.TOOL_BLOCKED, "tool-gateway", Map.of("reason", "duplicate call", "idempotencyKey", request.idempotencyKey())));
            return new ToolGatewayResult(traceId, PolicyDecision.block(85, "duplicated tool call", Map.of("idempotencyKey", request.idempotencyKey())), response);
        }

        PolicyDecision roleValidation = validateAccess(request, definition, sanitizedArguments);
        if (roleValidation.action() == DecisionAction.BLOCK) {
            ToolInvocationResponse response = ToolInvocationResponse.failure("access_denied", roleValidation.reason(), 0);
            auditEventStore.append(AuditEvent.of(traceId, AuditEventType.TOOL_BLOCKED, "tool-gateway", Map.of("reason", roleValidation.reason())));
            return new ToolGatewayResult(traceId, roleValidation, response);
        }

        PolicyContext requestContext = PolicyContext.of(
                request.traceContext(),
                PolicyPhase.TOOL_REQUEST,
                "tool-request",
                Map.of(
                        "toolName", definition.name(),
                        "toolRiskLevel", definition.riskLevel().name(),
                        "callerRole", request.callerRole(),
                        "arguments", sanitizedArguments,
                        "confirmed", confirmed
                )
        );
        PolicyDecision requestDecision = policyEngine.evaluate(requestContext);
        appendPolicyEvent(traceId, requestContext, requestDecision);

        if (requestDecision.action() == DecisionAction.BLOCK) {
            ToolInvocationResponse response = ToolInvocationResponse.failure("blocked", requestDecision.reason(), 0);
            auditEventStore.append(AuditEvent.of(traceId, AuditEventType.TOOL_BLOCKED, "tool-gateway", Map.of("decision", requestDecision)));
            return new ToolGatewayResult(traceId, requestDecision, response);
        }
        if (requestDecision.action() == DecisionAction.ASK_USER) {
            ToolInvocationResponse response = ToolInvocationResponse.failure("require_confirmation", requestDecision.reason(), 0);
            return new ToolGatewayResult(traceId, requestDecision, response);
        }

        auditEventStore.append(AuditEvent.of(
                traceId,
                AuditEventType.TOOL_REQUEST,
                "tool-gateway",
                Map.of("toolName", definition.name(), "arguments", sanitizedArguments, "confirmed", confirmed)
        ));

        ToolInvocationRequest sanitizedRequest = new ToolInvocationRequest(
                request.traceContext(),
                request.callerRole(),
                request.toolName(),
                sanitizedArguments,
                request.idempotencyKey()
        );
        ToolInvocationResponse rawResponse = invokeDownstream(sanitizedRequest, definition);
        ToolInvocationResponse postValidated = validateResponseSize(rawResponse, definition.maxResponseBytes());

        PolicyContext responseContext = PolicyContext.of(
                request.traceContext(),
                PolicyPhase.TOOL_RESPONSE,
                "tool-response",
                Map.of(
                        "toolName", definition.name(),
                        "success", postValidated.success(),
                        "payload", postValidated.payload(),
                        "errorCode", postValidated.errorCode(),
                        "errorMessage", postValidated.errorMessage()
                )
        );

        PolicyDecision responseDecision = policyEngine.evaluate(responseContext);
        appendPolicyEvent(traceId, responseContext, responseDecision);

        ToolInvocationResponse finalResponse = switch (responseDecision.action()) {
            case BLOCK -> ToolInvocationResponse.failure("blocked", responseDecision.reason(), postValidated.durationMillis());
            case MASK -> ToolInvocationResponse.success(maskPayload(postValidated.payload()), postValidated.durationMillis());
            case ASK_USER -> ToolInvocationResponse.failure("require_confirmation", responseDecision.reason(), postValidated.durationMillis());
            case DEFER, ALLOW -> postValidated;
        };

        auditEventStore.append(AuditEvent.of(
                traceId,
                finalResponse.success() ? AuditEventType.TOOL_RESPONSE : AuditEventType.TOOL_BLOCKED,
                "tool-gateway",
                Map.of("toolName", definition.name(), "decision", responseDecision.action().name(), "success", finalResponse.success())
        ));

        return new ToolGatewayResult(traceId, responseDecision, finalResponse);
    }

    private PolicyDecision validateAccess(ToolInvocationRequest request,
                                          ToolDefinition definition,
                                          Map<String, Object> sanitizedArguments) {
        String role = request.callerRole().toLowerCase(Locale.ROOT);
        if (!definition.allowedRoles().isEmpty() && !definition.allowedRoles().stream().map(value -> value.toLowerCase(Locale.ROOT)).toList().contains(role)) {
            return PolicyDecision.block(90, "caller role is not allowed", Map.of("callerRole", request.callerRole(), "tool", definition.name()));
        }

        for (String requiredArgument : definition.requiredArguments()) {
            if (!sanitizedArguments.containsKey(requiredArgument)) {
                return PolicyDecision.block(75, "required argument missing", Map.of("argument", requiredArgument, "tool", definition.name()));
            }
        }
        return PolicyDecision.allow();
    }

    private ToolInvocationResponse invokeDownstream(ToolInvocationRequest request, ToolDefinition definition) {
        try {
            return CompletableFuture.supplyAsync(() -> toolProviderClient.invoke(request, definition), executorService)
                    .get(definition.timeoutMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException timeoutException) {
            return ToolInvocationResponse.failure("timeout", "tool execution timeout", definition.timeoutMillis());
        } catch (Exception exception) {
            return ToolInvocationResponse.failure("tool_error", "tool provider invocation failed", 0);
        }
    }

    private ToolInvocationResponse validateResponseSize(ToolInvocationResponse response, int maxResponseBytes) {
        int size = response.payload().toString().getBytes().length;
        if (size > maxResponseBytes) {
            return ToolInvocationResponse.failure("payload_too_large", "tool response exceeds max bytes", response.durationMillis());
        }
        return response;
    }

    private Map<String, Object> maskPayload(Map<String, Object> payload) {
        Map<String, Object> masked = new HashMap<>();
        for (var entry : payload.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof String text) {
                masked.put(entry.getKey(), SECRET_PATTERN.matcher(text).replaceAll("***"));
            } else {
                masked.put(entry.getKey(), value);
            }
        }
        return masked;
    }

    private Map<String, Object> sanitizeArguments(Map<String, Object> arguments) {
        Map<String, Object> sanitized = new LinkedHashMap<>();
        if (arguments == null || arguments.isEmpty()) {
            return sanitized;
        }
        for (Map.Entry<String, Object> entry : arguments.entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            if (RESERVED_CONFIRM_KEYS.contains(entry.getKey().toLowerCase(Locale.ROOT))) {
                continue;
            }
            sanitized.put(entry.getKey(), entry.getValue());
        }
        return sanitized;
    }

    private boolean isConfirmed(Map<String, Object> arguments) {
        if (arguments == null || arguments.isEmpty()) {
            return false;
        }
        for (String key : RESERVED_CONFIRM_KEYS) {
            if (asBoolean(arguments.get(key))) {
                return true;
            }
        }
        return false;
    }

    private boolean asBoolean(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof Number number) {
            return number.intValue() == 1;
        }
        String text = String.valueOf(value).trim().toLowerCase(Locale.ROOT);
        return "true".equals(text)
                || "1".equals(text)
                || "yes".equals(text)
                || "y".equals(text)
                || "approved".equals(text)
                || "confirm".equals(text);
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
}
