package com.agentsecurity.start.dto.openai;

import com.fasterxml.jackson.annotation.JsonProperty;

public record OpenAiChoiceDto(
        int index,
        OpenAiResponseMessageDto message,
        @JsonProperty("finish_reason") String finishReason
) {
}
