package com.agentsecurity.common.scan;

import com.agentsecurity.common.policy.RiskLevel;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public record ScanFinding(
        String findingId,
        ScanTargetType targetType,
        String targetId,
        RiskLevel riskLevel,
        int riskScore,
        String title,
        String message,
        Map<String, Object> evidence
) {

    public ScanFinding {
        findingId = findingId == null ? "" : findingId;
        targetType = targetType == null ? ScanTargetType.SYSTEM : targetType;
        targetId = targetId == null ? "unknown" : targetId;
        riskLevel = riskLevel == null ? RiskLevel.LOW : riskLevel;
        riskScore = Math.max(0, Math.min(100, riskScore));
        title = title == null ? "" : title;
        message = message == null ? "" : message;
        evidence = evidence == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(evidence));
    }
}
