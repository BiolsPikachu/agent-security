package com.agentsecurity.start.dto.a2a;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record A2AMessageRequestDto(
        String messageId,
        String traceId,
        String runId,
        @NotBlank(message = "fromAgentId is required") String fromAgentId,
        @NotBlank(message = "toAgentId is required") String toAgentId,
        @NotBlank(message = "intent is required") String intent,
        Map<String, Object> payload,
        List<A2AAttachmentDto> attachments,
        Map<String, String> securityContext,
        String nonce,
        Instant sentAt,
        Long ttlMillis,
        String signature
) {
}
