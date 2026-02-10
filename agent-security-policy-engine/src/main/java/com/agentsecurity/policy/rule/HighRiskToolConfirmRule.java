package com.agentsecurity.policy.rule;

import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyDecision;
import com.agentsecurity.common.policy.PolicyPhase;
import com.agentsecurity.common.policy.RiskLevel;

import java.util.Map;

public class HighRiskToolConfirmRule implements PolicyRule {

    private final boolean blockOnHighRisk;
    private final boolean adminBypass;

    public HighRiskToolConfirmRule() {
        this(false, true);
    }

    public HighRiskToolConfirmRule(boolean blockOnHighRisk, boolean adminBypass) {
        this.blockOnHighRisk = blockOnHighRisk;
        this.adminBypass = adminBypass;
    }

    @Override
    public String name() {
        return "high-risk-tool-confirm-rule";
    }

    @Override
    public int priority() {
        return 30;
    }

    @Override
    public boolean supports(PolicyContext context) {
        return context.phase() == PolicyPhase.TOOL_REQUEST;
    }

    @Override
    public PolicyDecision evaluate(PolicyContext context) {
        Object riskValue = context.payload().getOrDefault("toolRiskLevel", RiskLevel.MEDIUM.name());
        RiskLevel riskLevel = RiskLevel.valueOf(riskValue.toString());
        String role = String.valueOf(context.payload().getOrDefault("callerRole", "user"));
        boolean highRisk = riskLevel == RiskLevel.HIGH || riskLevel == RiskLevel.CRITICAL;
        boolean adminRole = "admin".equalsIgnoreCase(role);
        boolean confirmed = isConfirmed(context.payload());

        if (confirmed) {
            return PolicyDecision.allow("high-risk tool execution confirmed by caller");
        }

        if (highRisk && (!adminBypass || !adminRole)) {
            if (blockOnHighRisk) {
                return PolicyDecision.block(
                        88,
                        "high-risk tool execution blocked",
                        Map.of(
                                "toolName", context.payload().getOrDefault("toolName", "unknown"),
                                "callerRole", role,
                                "toolRiskLevel", riskLevel.name()
                        )
                );
            }
            return PolicyDecision.askUser(
                    80,
                    "high-risk tool requires explicit approval",
                    Map.of(
                            "toolName", context.payload().getOrDefault("toolName", "unknown"),
                            "callerRole", role,
                            "toolRiskLevel", riskLevel.name(),
                            "confirmKey", "__confirm"
                    )
            );
        }
        return PolicyDecision.allow();
    }

    @SuppressWarnings("unchecked")
    private boolean isConfirmed(Map<String, Object> payload) {
        if (asBoolean(payload.get("confirmed")) || asBoolean(payload.get("confirm"))) {
            return true;
        }
        Object arguments = payload.get("arguments");
        if (arguments instanceof Map<?, ?> map) {
            Map<String, Object> argumentMap = (Map<String, Object>) map;
            return asBoolean(argumentMap.get("__confirm"))
                    || asBoolean(argumentMap.get("confirmed"))
                    || asBoolean(argumentMap.get("confirm"));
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
        String text = String.valueOf(value).trim().toLowerCase();
        return "true".equals(text)
                || "1".equals(text)
                || "yes".equals(text)
                || "y".equals(text)
                || "approved".equals(text)
                || "confirm".equals(text);
    }
}
