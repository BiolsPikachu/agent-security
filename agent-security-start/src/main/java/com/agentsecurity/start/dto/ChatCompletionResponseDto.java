package com.agentsecurity.start.dto;

import java.util.List;
import java.util.Map;

public record ChatCompletionResponseDto(
        String traceId,
        String action,
        String finishReason,
        String content,
        List<Map<String, Object>> toolCalls,
        String policyReason
) {
}
