package com.agentsecurity.start.dto.openai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OpenAiToolCallDto(
        String id,
        String type,
        OpenAiToolCallFunctionDto function
) {
}
