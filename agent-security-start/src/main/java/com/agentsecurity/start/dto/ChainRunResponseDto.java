package com.agentsecurity.start.dto;

import java.util.List;
import java.util.Map;

public record ChainRunResponseDto(
        String traceId,
        String modelDecision,
        String modelContent,
        List<Map<String, Object>> toolCalls,
        List<Map<String, Object>> toolResults
) {
}
