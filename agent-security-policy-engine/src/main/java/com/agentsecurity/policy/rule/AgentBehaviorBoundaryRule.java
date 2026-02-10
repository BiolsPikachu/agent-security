package com.agentsecurity.policy.rule;

import com.agentsecurity.common.policy.DecisionAction;
import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyDecision;
import com.agentsecurity.common.policy.PolicyPhase;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Agent Behavior Policy (ABP) runtime guard.
 *
 * <p>Unlike prompt/content filters, this rule enforces explicit behavior boundaries
 * across model/tool/skill/a2a/kb/mcp runtime actions.</p>
 */
public class AgentBehaviorBoundaryRule implements PolicyRule {

    private static final Set<PolicyPhase> DEFAULT_PHASES = EnumSet.of(
            PolicyPhase.INPUT,
            PolicyPhase.MODEL_REQUEST,
            PolicyPhase.TOOL_REQUEST,
            PolicyPhase.PRE_SKILL,
            PolicyPhase.PRE_A2A,
            PolicyPhase.KB_INGEST,
            PolicyPhase.KB_RETRIEVE,
            PolicyPhase.MCP_SCHEMA_SCAN,
            PolicyPhase.MCP_RUNTIME_SCAN
    );

    private final boolean enabled;
    private final List<BehaviorRuleConfig> rules;

    public AgentBehaviorBoundaryRule(boolean enabled, Collection<BehaviorRuleConfig> rules) {
        this.enabled = enabled;
        List<BehaviorRuleConfig> normalized = new ArrayList<>();
        if (rules != null) {
            for (BehaviorRuleConfig rule : rules) {
                if (rule == null || !rule.enabled()) {
                    continue;
                }
                normalized.add(rule.normalized());
            }
        }
        this.rules = List.copyOf(normalized);
    }

    @Override
    public String name() {
        return "agent-behavior-boundary-rule";
    }

    @Override
    public int priority() {
        // Higher than confirmation rules so boundary constraints win first.
        return 24;
    }

    @Override
    public boolean supports(PolicyContext context) {
        return enabled
                && !rules.isEmpty()
                && DEFAULT_PHASES.contains(context.phase());
    }

    @Override
    public PolicyDecision evaluate(PolicyContext context) {
        if (!supports(context)) {
            return PolicyDecision.allow();
        }

        for (BehaviorRuleConfig rule : rules) {
            if (!rule.matchesScope(context)) {
                continue;
            }
            Violation violation = rule.matchViolation(context);
            if (violation == null) {
                continue;
            }
            return decisionFor(rule, context, violation);
        }

        return PolicyDecision.allow();
    }

    private PolicyDecision decisionFor(BehaviorRuleConfig rule, PolicyContext context, Violation violation) {
        Map<String, Object> details = new HashMap<>();
        details.put("ruleName", rule.ruleName());
        details.put("phase", context.phase().name());
        details.put("matchedField", violation.field());
        details.put("matchedValue", violation.value());
        details.put("tenantId", context.traceContext().tenantId());
        details.put("agentId", context.traceContext().agentId());

        String reason = rule.reason() == null || rule.reason().isBlank()
                ? "agent behavior boundary violation"
                : rule.reason();
        if (rule.action() == DecisionAction.ASK_USER) {
            details.put("confirmKey", "__confirm");
            return PolicyDecision.askUser(rule.riskScore(), reason, details);
        }
        return PolicyDecision.block(rule.riskScore(), reason, details);
    }

    private record Violation(String field, String value) {
    }

    public record BehaviorRuleConfig(
            String ruleName,
            boolean enabled,
            Set<PolicyPhase> phases,
            Set<String> tenantIds,
            Set<String> agentIds,
            Set<String> callerRoles,
            Set<String> denyModels,
            Set<String> denyTools,
            Set<String> denySkills,
            Set<String> denyA2aIntents,
            Set<String> denyKbDocIds,
            Set<String> denyMcpTools,
            Set<String> payloadKeywords,
            DecisionAction action,
            int riskScore,
            String reason
    ) {

        public BehaviorRuleConfig normalized() {
            DecisionAction normalizedAction = (action == DecisionAction.ASK_USER) ? DecisionAction.ASK_USER : DecisionAction.BLOCK;
            return new BehaviorRuleConfig(
                    normalizeText(ruleName),
                    enabled,
                    phases == null || phases.isEmpty() ? DEFAULT_PHASES : EnumSet.copyOf(phases),
                    normalizeSet(tenantIds),
                    normalizeSet(agentIds),
                    normalizeSet(callerRoles),
                    normalizeSet(denyModels),
                    normalizeSet(denyTools),
                    normalizeSet(denySkills),
                    normalizeSet(denyA2aIntents),
                    normalizeSet(denyKbDocIds),
                    normalizeSet(denyMcpTools),
                    normalizeSet(payloadKeywords),
                    normalizedAction,
                    normalizeRiskScore(riskScore),
                    normalizeText(reason)
            );
        }

        private static Set<String> normalizeSet(Set<String> input) {
            if (input == null || input.isEmpty()) {
                return Set.of();
            }
            Set<String> result = new LinkedHashSet<>();
            for (String item : input) {
                if (item == null) {
                    continue;
                }
                String normalized = item.trim().toLowerCase(Locale.ROOT);
                if (!normalized.isBlank()) {
                    result.add(normalized);
                }
            }
            return Set.copyOf(result);
        }

        private static String normalizeText(String value) {
            if (value == null) {
                return "";
            }
            return value.trim();
        }

        private static int normalizeRiskScore(int value) {
            if (value <= 0) {
                return 88;
            }
            return Math.max(1, Math.min(100, value));
        }

        private boolean matchesScope(PolicyContext context) {
            if (context == null) {
                return false;
            }
            if (!phases.contains(context.phase())) {
                return false;
            }

            String tenantId = normalizeLower(context.traceContext().tenantId());
            if (!tenantIds.isEmpty() && !tenantIds.contains(tenantId)) {
                return false;
            }

            String agentId = normalizeLower(context.traceContext().agentId());
            if (!agentIds.isEmpty() && !agentIds.contains(agentId)) {
                return false;
            }

            String callerRole = extractCallerRole(context.payload());
            if (!callerRoles.isEmpty() && (callerRole.isBlank() || !callerRoles.contains(callerRole))) {
                return false;
            }
            return true;
        }

        private Violation matchViolation(PolicyContext context) {
            Map<String, Object> payload = context.payload();

            String model = extract(payload, "model");
            if (!denyModels.isEmpty() && !model.isBlank() && denyModels.contains(model)) {
                return new Violation("model", model);
            }

            String toolName = extract(payload, "toolName", "tool_name");
            if (!denyTools.isEmpty() && !toolName.isBlank() && denyTools.contains(toolName)) {
                return new Violation("toolName", toolName);
            }

            String skillId = extract(payload, "skillId", "skill_id");
            if (!denySkills.isEmpty() && !skillId.isBlank() && denySkills.contains(skillId)) {
                return new Violation("skillId", skillId);
            }

            String intent = extract(payload, "intent");
            if (!denyA2aIntents.isEmpty() && !intent.isBlank() && denyA2aIntents.contains(intent)) {
                return new Violation("intent", intent);
            }

            String docId = extract(payload, "docId", "doc_id");
            if (!denyKbDocIds.isEmpty() && !docId.isBlank() && denyKbDocIds.contains(docId)) {
                return new Violation("docId", docId);
            }

            String mcpTool = extract(payload, "toolName", "tool_name");
            if (!denyMcpTools.isEmpty() && !mcpTool.isBlank() && denyMcpTools.contains(mcpTool)) {
                return new Violation("mcpTool", mcpTool);
            }

            if (!payloadKeywords.isEmpty()) {
                String payloadText = (context.subject() + " " + String.valueOf(payload)).toLowerCase(Locale.ROOT);
                for (String keyword : payloadKeywords) {
                    if (payloadText.contains(keyword)) {
                        return new Violation("payloadKeyword", keyword);
                    }
                }
            }
            return null;
        }

        private String extractCallerRole(Map<String, Object> payload) {
            String direct = extract(payload, "callerRole", "caller_role");
            if (!direct.isBlank()) {
                return direct;
            }
            Object securityContext = payload.get("securityContext");
            if (securityContext instanceof Map<?, ?> map) {
                Object role = map.get("callerRole");
                if (role == null) {
                    role = map.get("caller_role");
                }
                return normalizeLower(stringValue(role));
            }
            return "";
        }

        private String extract(Map<String, Object> payload, String... keys) {
            if (payload == null || payload.isEmpty() || keys == null) {
                return "";
            }
            for (String key : keys) {
                if (key == null || key.isBlank()) {
                    continue;
                }
                String text = stringValue(payload.get(key));
                if (!text.isBlank()) {
                    return normalizeLower(text);
                }
            }
            return "";
        }

        private String stringValue(Object value) {
            if (value == null) {
                return "";
            }
            return String.valueOf(value).trim();
        }

        private String normalizeLower(String value) {
            if (value == null) {
                return "";
            }
            return value.trim().toLowerCase(Locale.ROOT);
        }
    }
}
