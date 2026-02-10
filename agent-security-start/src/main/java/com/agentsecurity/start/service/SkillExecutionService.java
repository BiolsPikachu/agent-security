package com.agentsecurity.start.service;

import com.agentsecurity.common.audit.AuditEvent;
import com.agentsecurity.common.audit.AuditEventType;
import com.agentsecurity.common.policy.DecisionAction;
import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyDecision;
import com.agentsecurity.common.policy.PolicyPhase;
import com.agentsecurity.common.skill.SkillDefinition;
import com.agentsecurity.common.skill.SkillInvocationRequest;
import com.agentsecurity.common.skill.SkillInvocationResponse;
import com.agentsecurity.common.tool.ToolInvocationRequest;
import com.agentsecurity.policy.engine.PolicyEngine;
import com.agentsecurity.storage.api.AuditEventStore;
import com.agentsecurity.storage.api.IdempotencyStore;
import com.agentsecurity.tool.service.SecureToolGatewayService;
import com.agentsecurity.tool.service.ToolGatewayResult;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class SkillExecutionService {

    private static final Set<String> RESERVED_CONFIRM_KEYS = Set.of("__confirm", "confirm", "confirmed");

    private final SkillRegistryService skillRegistryService;
    private final SecureToolGatewayService secureToolGatewayService;
    private final PolicyEngine policyEngine;
    private final AuditEventStore auditEventStore;
    private final IdempotencyStore idempotencyStore;

    public SkillExecutionService(SkillRegistryService skillRegistryService,
                                 SecureToolGatewayService secureToolGatewayService,
                                 PolicyEngine policyEngine,
                                 AuditEventStore auditEventStore,
                                 IdempotencyStore idempotencyStore) {
        this.skillRegistryService = skillRegistryService;
        this.secureToolGatewayService = secureToolGatewayService;
        this.policyEngine = policyEngine;
        this.auditEventStore = auditEventStore;
        this.idempotencyStore = idempotencyStore;
    }

    public SkillGatewayResult execute(SkillInvocationRequest request) {
        Map<String, Object> sanitizedInput = sanitizeInput(request.input());
        boolean confirmed = isConfirmed(request.input());

        if (!idempotencyStore.putIfAbsent(request.idempotencyKey(), Duration.ofMinutes(5))) {
            PolicyDecision decision = PolicyDecision.block(85, "duplicated skill request", Map.of("idempotencyKey", request.idempotencyKey()));
            return new SkillGatewayResult(request.traceContext().traceId(), request.skillId(), decision,
                    SkillInvocationResponse.failure("duplicate_request", decision.reason(), 0));
        }

        SkillDefinition skillDefinition = skillRegistryService.resolve(request.skillId())
                .orElse(null);
        if (skillDefinition == null) {
            PolicyDecision decision = PolicyDecision.block(90, "skill not found", Map.of("skillId", request.skillId()));
            return new SkillGatewayResult(request.traceContext().traceId(), request.skillId(), decision,
                    SkillInvocationResponse.failure("skill_not_found", decision.reason(), 0));
        }

        PolicyDecision accessDecision = validateAccess(skillDefinition, request, sanitizedInput);
        if (accessDecision.action() == DecisionAction.BLOCK) {
            return new SkillGatewayResult(request.traceContext().traceId(), skillDefinition.skillId(), accessDecision,
                    SkillInvocationResponse.failure("access_denied", accessDecision.reason(), 0));
        }

        PolicyContext preContext = PolicyContext.of(
                request.traceContext(),
                PolicyPhase.PRE_SKILL,
                "skill-request",
                Map.of(
                        "skillId", skillDefinition.skillId(),
                        "skillRiskLevel", skillDefinition.riskLevel().name(),
                        "confirmRequired", skillDefinition.confirmRequired(),
                        "callerRole", request.callerRole(),
                        "input", sanitizedInput,
                        "confirmed", confirmed
                )
        );
        PolicyDecision preDecision = policyEngine.evaluate(preContext);
        appendPolicyEvent(request.traceContext().traceId(), preContext, preDecision);
        if (preDecision.action() == DecisionAction.BLOCK || preDecision.action() == DecisionAction.ASK_USER) {
            return new SkillGatewayResult(request.traceContext().traceId(), skillDefinition.skillId(), preDecision,
                    SkillInvocationResponse.failure(
                            preDecision.action() == DecisionAction.ASK_USER ? "require_confirmation" : "blocked",
                            preDecision.reason(),
                            0
                    ));
        }

        long start = System.currentTimeMillis();
        auditEventStore.append(AuditEvent.of(request.traceContext().traceId(), AuditEventType.SKILL_REQUEST, "skill-gateway",
                Map.of("skillId", skillDefinition.skillId(), "toolCount", skillDefinition.toolCodes().size())));

        List<Map<String, Object>> stepResults = new ArrayList<>();
        boolean allSuccess = true;

        for (String toolCode : skillDefinition.toolCodes()) {
            Map<String, Object> arguments = extractToolArguments(sanitizedInput, toolCode);
            ToolInvocationRequest toolRequest = new ToolInvocationRequest(
                    request.traceContext(),
                    request.callerRole(),
                    toolCode,
                    arguments,
                    request.idempotencyKey() + ":" + toolCode
            );
            ToolGatewayResult toolResult = secureToolGatewayService.invoke(toolRequest);
            if (!toolResult.response().success()) {
                allSuccess = false;
            }
            stepResults.add(Map.of(
                    "toolCode", toolCode,
                    "decision", toolResult.policyDecision().action().name(),
                    "success", toolResult.response().success(),
                    "payload", toolResult.response().payload(),
                    "errorCode", toolResult.response().errorCode(),
                    "errorMessage", toolResult.response().errorMessage()
            ));
        }

        Map<String, Object> output = new LinkedHashMap<>();
        output.put("skillId", skillDefinition.skillId());
        output.put("steps", stepResults);
        output.put("success", allSuccess);

        PolicyContext postContext = PolicyContext.of(
                request.traceContext(),
                PolicyPhase.POST_SKILL,
                "skill-response",
                Map.of(
                        "skillId", skillDefinition.skillId(),
                        "callerRole", request.callerRole(),
                        "output", output
                )
        );
        PolicyDecision postDecision = policyEngine.evaluate(postContext);
        appendPolicyEvent(request.traceContext().traceId(), postContext, postDecision);

        SkillInvocationResponse response = switch (postDecision.action()) {
            case BLOCK -> SkillInvocationResponse.failure("blocked", postDecision.reason(), System.currentTimeMillis() - start);
            case MASK -> SkillInvocationResponse.success(maskSensitiveOutput(output), System.currentTimeMillis() - start);
            case ASK_USER -> SkillInvocationResponse.failure("require_confirmation", postDecision.reason(), System.currentTimeMillis() - start);
            case DEFER, ALLOW -> allSuccess
                    ? SkillInvocationResponse.success(output, System.currentTimeMillis() - start)
                    : SkillInvocationResponse.failure("step_failed", "one or more skill steps failed", System.currentTimeMillis() - start);
        };

        auditEventStore.append(AuditEvent.of(
                request.traceContext().traceId(),
                response.success() ? AuditEventType.SKILL_RESPONSE : AuditEventType.SKILL_BLOCKED,
                "skill-gateway",
                Map.of(
                        "skillId", skillDefinition.skillId(),
                        "decision", postDecision.action().name(),
                        "success", response.success(),
                        "durationMillis", response.durationMillis()
                )
        ));

        return new SkillGatewayResult(request.traceContext().traceId(), skillDefinition.skillId(), postDecision, response);
    }

    private PolicyDecision validateAccess(SkillDefinition skillDefinition,
                                          SkillInvocationRequest request,
                                          Map<String, Object> sanitizedInput) {
        if (!skillDefinition.allowedCallers().isEmpty() && !skillDefinition.allowedCallers().contains(request.callerAgentId())) {
            return PolicyDecision.block(88, "caller agent is not allowed", Map.of(
                    "skillId", skillDefinition.skillId(),
                    "callerAgentId", request.callerAgentId()
            ));
        }

        for (String requiredField : skillDefinition.requiredInputFields()) {
            if (!sanitizedInput.containsKey(requiredField)) {
                return PolicyDecision.block(75, "required input field missing", Map.of(
                        "skillId", skillDefinition.skillId(),
                        "requiredField", requiredField
                ));
            }
        }
        return PolicyDecision.allow();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> extractToolArguments(Map<String, Object> input, String toolCode) {
        if (input == null || input.isEmpty()) {
            return Map.of();
        }

        Object specific = input.get(toolCode);
        if (specific instanceof Map<?, ?> map) {
            return sanitizeInput((Map<String, Object>) map);
        }

        String normalized = toolCode.toLowerCase(Locale.ROOT).replace('.', '_');
        Object alternate = input.get(normalized);
        if (alternate instanceof Map<?, ?> map) {
            return sanitizeInput((Map<String, Object>) map);
        }

        return sanitizeInput(input);
    }

    private Map<String, Object> maskSensitiveOutput(Map<String, Object> output) {
        Map<String, Object> masked = new LinkedHashMap<>();
        for (var entry : output.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof String text) {
                masked.put(entry.getKey(), text.replaceAll("(sk-[A-Za-z0-9]{10,})|(AKIA[0-9A-Z]{16})", "***"));
            } else {
                masked.put(entry.getKey(), value);
            }
        }
        return masked;
    }

    private void appendPolicyEvent(String traceId, PolicyContext context, PolicyDecision decision) {
        if (decision.action() == DecisionAction.ALLOW) {
            return;
        }
        auditEventStore.append(AuditEvent.of(traceId, AuditEventType.POLICY_HIT, "policy-engine", Map.of(
                "phase", context.phase().name(),
                "action", decision.action().name(),
                "riskScore", decision.riskScore(),
                "reason", decision.reason(),
                "details", decision.details()
        )));
    }

    private Map<String, Object> sanitizeInput(Map<String, Object> input) {
        if (input == null || input.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> sanitized = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : input.entrySet()) {
            String key = entry.getKey();
            if (key == null) {
                continue;
            }
            if (RESERVED_CONFIRM_KEYS.contains(key.toLowerCase(Locale.ROOT))) {
                continue;
            }
            sanitized.put(key, entry.getValue());
        }
        return sanitized;
    }

    private boolean isConfirmed(Map<String, Object> input) {
        if (input == null || input.isEmpty()) {
            return false;
        }
        for (String key : RESERVED_CONFIRM_KEYS) {
            if (asBoolean(input.get(key))) {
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
}
