package com.agentsecurity.start.dto.platform;

import com.agentsecurity.common.policy.RiskLevel;

import java.util.List;
import java.util.Map;

public record UniversalSkillAssetDto(
        String skillId,
        String name,
        RiskLevel riskLevel,
        boolean confirmRequired,
        List<String> toolCodes,
        List<String> requiredInputs,
        Map<String, String> resourceScopes
) {
}
