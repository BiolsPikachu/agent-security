package com.agentsecurity.start.dto.control;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record ControlUpsertAgentRegistrationRequest(
        String agentId,
        String tenantId,
        String connectionId,
        String externalAgentId,
        @NotBlank(message = "agentName is required") String agentName,
        String runtimeType,
        Boolean enabled,
        Map<String, String> labels,
        Map<String, Object> metadata
) {
}
