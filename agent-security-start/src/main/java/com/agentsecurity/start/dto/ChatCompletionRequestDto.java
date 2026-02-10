package com.agentsecurity.start.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;
import java.util.Map;

public record ChatCompletionRequestDto(
        String traceId,
        String tenantId,
        String agentId,
        String sessionId,
        String userId,
        String model,
        @Valid @NotEmpty(message = "messages cannot be empty") List<MessageDto> messages,
        @JsonProperty("temperature") Double temperature,
        @JsonProperty("max_tokens") Integer maxTokens,
        Map<String, Object> metadata
) {
}
