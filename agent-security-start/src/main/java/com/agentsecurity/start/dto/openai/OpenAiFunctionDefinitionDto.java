package com.agentsecurity.start.dto.openai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OpenAiFunctionDefinitionDto(
        String name,
        String description,
        Map<String, Object> parameters
) {
}
