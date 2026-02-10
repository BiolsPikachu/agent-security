package com.agentsecurity.policy.rule;

import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyDecision;
import com.agentsecurity.common.policy.PolicyPhase;
import com.agentsecurity.common.policy.RiskLevel;

import java.util.Map;

public class HighRiskSkillConfirmRule implements PolicyRule {

    private final boolean blockOnHighRisk;
    private final boolean adminBypass;

    public HighRiskSkillConfirmRule() {
        this(false, true);
    }

    public HighRiskSkillConfirmRule(boolean blockOnHighRisk, boolean adminBypass) {
        this.blockOnHighRisk = blockOnHighRisk;
        this.adminBypass = adminBypass;
    }

    @Override
    public String name() {
        return "high-risk-skill-confirm-rule";
    }

    @Override
    public int priority() {
        return 32;
    }

    @Override
    public boolean supports(PolicyContext context) {
        return context.phase() == PolicyPhase.PRE_SKILL;
    }

    @Override
    public PolicyDecision evaluate(PolicyContext context) {
        String callerRole = String.valueOf(context.payload().getOrDefault("callerRole", "service"));
        RiskLevel riskLevel = RiskLevel.valueOf(String.valueOf(context.payload().getOrDefault("skillRiskLevel", RiskLevel.MEDIUM.name())));
        boolean confirmRequired = Boolean.parseBoolean(String.valueOf(context.payload().getOrDefault("confirmRequired", false)));
        boolean confirmed = isConfirmed(context.payload());

        if (adminBypass && "admin".equalsIgnoreCase(callerRole)) {
            return PolicyDecision.allow();
        }

        if (confirmed) {
            return PolicyDecision.allow("high-risk skill execution confirmed by caller");
        }

        if (confirmRequired || riskLevel == RiskLevel.HIGH || riskLevel == RiskLevel.CRITICAL) {
            if (blockOnHighRisk) {
                return PolicyDecision.block(
                        88,
                        "high-risk skill execution blocked",
                        Map.of(
                                "skillId", context.payload().getOrDefault("skillId", "unknown"),
                                "callerRole", callerRole,
                                "skillRiskLevel", riskLevel.name(),
                                "confirmRequired", confirmRequired
                        )
                );
            }
            return PolicyDecision.askUser(
                    82,
                    "high-risk skill requires explicit approval",
                    Map.of(
                            "skillId", context.payload().getOrDefault("skillId", "unknown"),
                            "callerRole", callerRole,
                            "skillRiskLevel", riskLevel.name(),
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
        Object input = payload.get("input");
        if (input instanceof Map<?, ?> map) {
            Map<String, Object> inputMap = (Map<String, Object>) map;
            return asBoolean(inputMap.get("__confirm"))
                    || asBoolean(inputMap.get("confirmed"))
                    || asBoolean(inputMap.get("confirm"));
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
