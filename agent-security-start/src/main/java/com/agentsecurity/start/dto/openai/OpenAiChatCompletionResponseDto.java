package com.agentsecurity.start.dto.openai;

import java.util.List;

public record OpenAiChatCompletionResponseDto(
        String id,
        String object,
        long created,
        String model,
        List<OpenAiChoiceDto> choices,
        OpenAiUsageDto usage
) {
}
