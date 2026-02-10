package com.agentsecurity.start.dto.openai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OpenAiChatMessageDto(
        String role,
        Object content,
        String name,
        @JsonProperty("tool_call_id") String toolCallId,
        @JsonProperty("tool_calls") List<OpenAiToolCallDto> toolCalls
) {
}
