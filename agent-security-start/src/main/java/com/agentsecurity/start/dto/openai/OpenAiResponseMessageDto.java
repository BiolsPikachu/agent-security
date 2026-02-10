package com.agentsecurity.start.dto.openai;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record OpenAiResponseMessageDto(
        String role,
        String content,
        List<OpenAiToolCallDto> toolCalls
) {
}
