package com.agentsecurity.start.dto.a2a;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record A2ASignRequestDto(
        @NotBlank(message = "fromAgentId is required") String fromAgentId,
        @NotBlank(message = "toAgentId is required") String toAgentId,
        @NotBlank(message = "intent is required") String intent,
        Map<String, Object> payload,
        String nonce,
        Long sentAtEpochMillis
) {
}
