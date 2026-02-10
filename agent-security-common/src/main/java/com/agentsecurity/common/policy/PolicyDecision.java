package com.agentsecurity.common.policy;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public record PolicyDecision(
        DecisionAction action,
        RiskLevel riskLevel,
        int riskScore,
        String reason,
        Map<String, Object> details
) {

    public PolicyDecision {
        Objects.requireNonNull(action, "action cannot be null");
        Objects.requireNonNull(riskLevel, "riskLevel cannot be null");
        riskScore = Math.min(100, Math.max(0, riskScore));
        details = details == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(details));
    }

    public static PolicyDecision allow() {
        return new PolicyDecision(DecisionAction.ALLOW, RiskLevel.LOW, 0, "allowed", Collections.emptyMap());
    }

    public static PolicyDecision allow(String reason) {
        return new PolicyDecision(DecisionAction.ALLOW, RiskLevel.LOW, 0, reason, Collections.emptyMap());
    }

    public static PolicyDecision mask(int score, String reason, Map<String, Object> details) {
        return new PolicyDecision(DecisionAction.MASK, RiskLevel.MEDIUM, score, reason, details);
    }

    public static PolicyDecision block(int score, String reason, Map<String, Object> details) {
        return new PolicyDecision(DecisionAction.BLOCK, RiskLevel.CRITICAL, score, reason, details);
    }

    public static PolicyDecision askUser(int score, String reason, Map<String, Object> details) {
        return new PolicyDecision(DecisionAction.ASK_USER, RiskLevel.HIGH, score, reason, details);
    }

    public static PolicyDecision defer(int score, String reason, Map<String, Object> details) {
        return new PolicyDecision(DecisionAction.DEFER, RiskLevel.MEDIUM, score, reason, details);
    }
}
