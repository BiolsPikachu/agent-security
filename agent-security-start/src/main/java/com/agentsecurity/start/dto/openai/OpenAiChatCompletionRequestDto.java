package com.agentsecurity.start.dto.openai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OpenAiChatCompletionRequestDto(
        @NotBlank(message = "model is required") String model,
        @Valid @NotEmpty(message = "messages cannot be empty") List<OpenAiChatMessageDto> messages,
        Double temperature,
        @JsonProperty("max_tokens") Integer maxTokens,
        List<OpenAiToolDefinitionDto> tools,
        @JsonProperty("tool_choice") Object toolChoice,
        Boolean stream,
        String user
) {
}
