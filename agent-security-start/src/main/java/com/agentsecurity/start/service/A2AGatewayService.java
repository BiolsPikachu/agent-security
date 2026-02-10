package com.agentsecurity.start.service;

import com.agentsecurity.common.a2a.A2AMessageEnvelope;
import com.agentsecurity.common.audit.AuditEvent;
import com.agentsecurity.common.audit.AuditEventType;
import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.policy.DecisionAction;
import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyDecision;
import com.agentsecurity.common.policy.PolicyPhase;
import com.agentsecurity.policy.engine.PolicyEngine;
import com.agentsecurity.storage.api.AuditEventStore;
import com.agentsecurity.storage.api.IdempotencyStore;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public class A2AGatewayService {

    private static final Pattern SECRET_PATTERN = Pattern.compile("(sk-[A-Za-z0-9]{10,})|(AKIA[0-9A-Z]{16})");

    private final PolicyEngine policyEngine;
    private final AuditEventStore auditEventStore;
    private final IdempotencyStore idempotencyStore;
    private final A2ASignatureService signatureService;
    private final A2AMessagePublisher messagePublisher;
    private final long replayWindowMillis;
    private final long nonceTtlMillis;
    private final boolean publishRequired;
    private final List<String> defaultHighRiskIntents;

    public A2AGatewayService(PolicyEngine policyEngine,
                             AuditEventStore auditEventStore,
                             IdempotencyStore idempotencyStore,
                             A2ASignatureService signatureService,
                             A2AMessagePublisher messagePublisher,
                             long replayWindowMillis,
                             long nonceTtlMillis,
                             boolean publishRequired,
                             List<String> defaultHighRiskIntents) {
        this.policyEngine = policyEngine;
        this.auditEventStore = auditEventStore;
        this.idempotencyStore = idempotencyStore;
        this.signatureService = signatureService;
        this.messagePublisher = messagePublisher;
        this.replayWindowMillis = replayWindowMillis <= 0 ? 300_000L : replayWindowMillis;
        this.nonceTtlMillis = nonceTtlMillis <= 0 ? 300_000L : nonceTtlMillis;
        this.publishRequired = publishRequired;
        this.defaultHighRiskIntents = defaultHighRiskIntents == null
                ? List.of()
                : Collections.unmodifiableList(new ArrayList<>(defaultHighRiskIntents));
    }

    public A2AGatewayResult relay(A2AMessageEnvelope envelope) {
        TraceContext traceContext = toTraceContext(envelope);

        PolicyDecision transportDecision = validateTransport(envelope);
        if (transportDecision.action() == DecisionAction.BLOCK) {
            appendBlockedEvent(envelope, transportDecision, "transport");
            return new A2AGatewayResult(
                    traceContext.traceId(),
                    envelope.runId(),
                    envelope.messageId(),
                    transportDecision,
                    false,
                    false,
                    Map.of("reason", transportDecision.reason())
            );
        }

        PolicyContext preContext = PolicyContext.of(
                traceContext,
                PolicyPhase.PRE_A2A,
                "a2a-pre",
                toPolicyPayload(envelope)
        );
        PolicyDecision preDecision = policyEngine.evaluate(preContext);
        appendPolicyEvent(traceContext.traceId(), preContext, preDecision);

        auditEventStore.append(AuditEvent.of(
                traceContext.traceId(),
                AuditEventType.A2A_REQUEST,
                "a2a-gateway",
                Map.of(
                        "runId", envelope.runId(),
                        "messageId", envelope.messageId(),
                        "fromAgentId", envelope.fromAgentId(),
                        "toAgentId", envelope.toAgentId(),
                        "intent", envelope.intent(),
                        "decision", preDecision.action().name()
                )
        ));

        if (preDecision.action() == DecisionAction.BLOCK || preDecision.action() == DecisionAction.ASK_USER) {
            appendBlockedEvent(envelope, preDecision, "pre-policy");
            return new A2AGatewayResult(
                    traceContext.traceId(),
                    envelope.runId(),
                    envelope.messageId(),
                    preDecision,
                    false,
                    false,
                    Map.of("reason", preDecision.reason())
            );
        }

        Object payloadOutput = preDecision.action() == DecisionAction.MASK
                ? sanitize(envelope.payload())
                : envelope.payload();

        Map<String, Object> relayOutput = new LinkedHashMap<>();
        relayOutput.put("fromAgentId", envelope.fromAgentId());
        relayOutput.put("toAgentId", envelope.toAgentId());
        relayOutput.put("intent", envelope.intent());
        relayOutput.put("payload", payloadOutput);
        relayOutput.put("attachments", envelope.attachments());
        relayOutput.put("securityContext", envelope.securityContext());
        relayOutput.put("acceptedAt", Instant.now().toString());

        PolicyContext postContext = PolicyContext.of(
                traceContext,
                PolicyPhase.POST_A2A,
                "a2a-post",
                Map.of(
                        "fromAgentId", envelope.fromAgentId(),
                        "toAgentId", envelope.toAgentId(),
                        "intent", envelope.intent(),
                        "output", relayOutput
                )
        );
        PolicyDecision postDecision = policyEngine.evaluate(postContext);
        appendPolicyEvent(traceContext.traceId(), postContext, postDecision);

        if (postDecision.action() == DecisionAction.BLOCK || postDecision.action() == DecisionAction.ASK_USER) {
            appendBlockedEvent(envelope, postDecision, "post-policy");
            return new A2AGatewayResult(
                    traceContext.traceId(),
                    envelope.runId(),
                    envelope.messageId(),
                    postDecision,
                    false,
                    false,
                    Map.of("reason", postDecision.reason())
            );
        }

        Map<String, Object> finalOutput = postDecision.action() == DecisionAction.MASK
                ? castMap(sanitize(relayOutput))
                : relayOutput;

        auditEventStore.append(AuditEvent.of(
                traceContext.traceId(),
                AuditEventType.A2A_RESPONSE,
                "a2a-gateway",
                Map.of(
                        "runId", envelope.runId(),
                        "messageId", envelope.messageId(),
                        "fromAgentId", envelope.fromAgentId(),
                        "toAgentId", envelope.toAgentId(),
                        "intent", envelope.intent(),
                        "decision", postDecision.action().name()
                )
        ));

        boolean published = publishResult(envelope, finalOutput);
        if (!published && publishRequired) {
            PolicyDecision publishDecision = PolicyDecision.block(
                    83,
                    "failed to publish A2A message to Kafka",
                    Map.of("messageId", envelope.messageId())
            );
            appendBlockedEvent(envelope, publishDecision, "kafka-publish");
            return new A2AGatewayResult(
                    traceContext.traceId(),
                    envelope.runId(),
                    envelope.messageId(),
                    publishDecision,
                    false,
                    false,
                    Map.of("reason", publishDecision.reason())
            );
        }

        return new A2AGatewayResult(
                traceContext.traceId(),
                envelope.runId(),
                envelope.messageId(),
                postDecision,
                true,
                published,
                finalOutput
        );
    }

    private PolicyDecision validateTransport(A2AMessageEnvelope envelope) {
        if (!signatureService.verify(envelope)) {
            return PolicyDecision.block(92, "invalid A2A signature", Map.of("messageId", envelope.messageId()));
        }

        if (!isWithinTimeWindow(envelope.sentAt(), envelope.ttlMillis())) {
            return PolicyDecision.block(88, "A2A message expired or outside replay window", Map.of(
                    "messageId", envelope.messageId(),
                    "sentAt", envelope.sentAt().toString(),
                    "ttlMillis", envelope.ttlMillis(),
                    "replayWindowMillis", replayWindowMillis
            ));
        }

        String nonceKey = String.join(":", "a2a", envelope.fromAgentId(), envelope.nonce());
        Duration nonceTtl = Duration.ofMillis(Math.max(1_000L, Math.min(nonceTtlMillis, envelope.ttlMillis())));
        if (!idempotencyStore.putIfAbsent(nonceKey, nonceTtl)) {
            return PolicyDecision.block(90, "replayed A2A nonce detected", Map.of(
                    "messageId", envelope.messageId(),
                    "nonce", envelope.nonce()
            ));
        }

        return PolicyDecision.allow();
    }

    private boolean isWithinTimeWindow(Instant sentAt, long ttlMillis) {
        Instant now = Instant.now();
        Instant lowerBound = now.minusMillis(replayWindowMillis);
        Instant upperBound = now.plusMillis(15_000L);
        if (sentAt.isBefore(lowerBound) || sentAt.isAfter(upperBound)) {
            return false;
        }

        long effectiveTtl = ttlMillis <= 0 ? replayWindowMillis : Math.min(ttlMillis, replayWindowMillis);
        return !sentAt.plusMillis(effectiveTtl).isBefore(now);
    }

    private TraceContext toTraceContext(A2AMessageEnvelope envelope) {
        Map<String, String> securityContext = envelope.securityContext();
        TraceContext.Builder builder = TraceContext.builder()
                .traceId(envelope.traceId())
                .tenantId(firstNonBlank(
                        securityContext.get("tenantId"),
                        securityContext.get("tenant_id"),
                        "default-tenant"
                ))
                .agentId(firstNonBlank(envelope.toAgentId(), securityContext.get("agentId"), "default-agent"))
                .sessionId(firstNonBlank(
                        securityContext.get("sessionId"),
                        securityContext.get("session_id"),
                        envelope.runId()
                ))
                .userId(firstNonBlank(
                        securityContext.get("userId"),
                        securityContext.get("user_id"),
                        envelope.fromAgentId()
                ))
                .tag("fromAgentId", envelope.fromAgentId())
                .tag("toAgentId", envelope.toAgentId())
                .tag("runId", envelope.runId());

        securityContext.forEach((key, value) -> {
            if (key != null && value != null) {
                builder.tag("ctx_" + key, value);
            }
        });
        return builder.build();
    }

    private Map<String, Object> toPolicyPayload(A2AMessageEnvelope envelope) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("fromAgentId", envelope.fromAgentId());
        payload.put("toAgentId", envelope.toAgentId());
        payload.put("intent", envelope.intent());
        payload.put("payload", envelope.payload());
        payload.put("attachments", envelope.attachments());
        payload.put("securityContext", envelope.securityContext());
        payload.put("callerRole", firstNonBlank(
                envelope.securityContext().get("callerRole"),
                envelope.securityContext().get("caller_role"),
                "service"
        ));
        payload.put("confirmed", isConfirmedMessage(envelope));

        String highRiskIntents = firstNonBlank(
                envelope.securityContext().get("highRiskIntents"),
                envelope.securityContext().get("high_risk_intents")
        );
        if (highRiskIntents != null) {
            payload.put("highRiskIntents", splitCsv(highRiskIntents));
        } else if (!defaultHighRiskIntents.isEmpty()) {
            payload.put("highRiskIntents", defaultHighRiskIntents);
        }

        return payload;
    }

    private List<String> splitCsv(String text) {
        List<String> values = new ArrayList<>();
        for (String part : text.split(",")) {
            String value = part.trim().toLowerCase(Locale.ROOT);
            if (!value.isBlank()) {
                values.add(value);
            }
        }
        return values;
    }

    @SuppressWarnings("unchecked")
    private boolean isConfirmedMessage(A2AMessageEnvelope envelope) {
        if (asBoolean(firstNonBlank(
                envelope.securityContext().get("confirmed"),
                envelope.securityContext().get("confirm"),
                envelope.securityContext().get("__confirm")))) {
            return true;
        }
        if (envelope.payload() instanceof Map<?, ?> map) {
            Map<String, Object> payloadMap = (Map<String, Object>) map;
            return asBoolean(payloadMap.get("__confirm"))
                    || asBoolean(payloadMap.get("confirmed"))
                    || asBoolean(payloadMap.get("confirm"));
        }
        return false;
    }

    private String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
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

    private Object sanitize(Object value) {
        if (value instanceof String text) {
            return SECRET_PATTERN.matcher(text).replaceAll("***");
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> sanitized = new LinkedHashMap<>();
            for (var entry : map.entrySet()) {
                sanitized.put(String.valueOf(entry.getKey()), sanitize(entry.getValue()));
            }
            return sanitized;
        }
        if (value instanceof Iterable<?> iterable) {
            List<Object> sanitized = new ArrayList<>();
            for (Object item : iterable) {
                sanitized.add(sanitize(item));
            }
            return sanitized;
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> castMap(Object value) {
        if (value instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        return Map.of("value", value);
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

    private void appendBlockedEvent(A2AMessageEnvelope envelope, PolicyDecision decision, String stage) {
        auditEventStore.append(AuditEvent.of(
                envelope.traceId(),
                AuditEventType.A2A_BLOCKED,
                "a2a-gateway",
                Map.of(
                        "runId", envelope.runId(),
                        "messageId", envelope.messageId(),
                        "fromAgentId", envelope.fromAgentId(),
                        "toAgentId", envelope.toAgentId(),
                        "intent", envelope.intent(),
                        "stage", stage,
                        "decision", decision.action().name(),
                        "riskScore", decision.riskScore(),
                        "reason", decision.reason()
                )
        ));
    }

    private boolean publishResult(A2AMessageEnvelope envelope, Map<String, Object> finalOutput) {
        if (messagePublisher == null || !messagePublisher.isEnabled()) {
            return false;
        }
        try {
            messagePublisher.publish(envelope, finalOutput);
            return true;
        } catch (Exception exception) {
            auditEventStore.append(AuditEvent.of(
                    envelope.traceId(),
                    AuditEventType.A2A_BLOCKED,
                    "a2a-kafka",
                    Map.of(
                            "messageId", envelope.messageId(),
                            "reason", "kafka_publish_failed",
                            "error", exception.getMessage()
                    )
            ));
            return false;
        }
    }
}
