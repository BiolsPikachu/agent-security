package com.agentsecurity.start.dto.openai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OpenAiToolDefinitionDto(
        String type,
        OpenAiFunctionDefinitionDto function
) {
}
