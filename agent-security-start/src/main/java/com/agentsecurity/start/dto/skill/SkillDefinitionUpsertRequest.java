package com.agentsecurity.start.dto.skill;

import com.agentsecurity.common.policy.RiskLevel;
import jakarta.validation.constraints.NotBlank;

import java.util.List;
import java.util.Map;
import java.util.Set;

public record SkillDefinitionUpsertRequest(
        @NotBlank(message = "skillId is required") String skillId,
        String name,
        String description,
        RiskLevel riskLevel,
        Set<String> allowedCallers,
        List<String> toolCodes,
        Set<String> requiredInputFields,
        Map<String, String> resourceScopes,
        Boolean confirmRequired,
        Integer timeoutMillis
) {
}
