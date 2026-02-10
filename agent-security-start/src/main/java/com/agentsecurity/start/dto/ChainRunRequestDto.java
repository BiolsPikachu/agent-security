package com.agentsecurity.start.dto;

import jakarta.validation.constraints.NotBlank;

public record ChainRunRequestDto(
        String traceId,
        String tenantId,
        String agentId,
        String sessionId,
        String userId,
        String model,
        String callerRole,
        @NotBlank(message = "input is required") String input
) {
}
