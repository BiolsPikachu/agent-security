package com.agentsecurity.start.dto.platform;

import com.agentsecurity.common.policy.RiskLevel;

import java.util.List;
import java.util.Map;

public record UniversalToolAssetDto(
        String toolName,
        String description,
        RiskLevel riskLevel,
        List<String> allowedRoles,
        List<String> requiredArguments,
        Map<String, Object> schema,
        Integer timeoutMillis,
        Integer maxResponseBytes
) {
}
