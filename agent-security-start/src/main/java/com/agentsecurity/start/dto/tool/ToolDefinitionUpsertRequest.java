package com.agentsecurity.start.dto.tool;

import com.agentsecurity.common.policy.RiskLevel;
import jakarta.validation.constraints.NotBlank;

import java.util.Set;

public record ToolDefinitionUpsertRequest(
        @NotBlank(message = "name is required") String name,
        String description,
        RiskLevel riskLevel,
        Set<String> allowedRoles,
        Set<String> requiredArguments,
        Integer timeoutMillis,
        Integer maxResponseBytes
) {
}
