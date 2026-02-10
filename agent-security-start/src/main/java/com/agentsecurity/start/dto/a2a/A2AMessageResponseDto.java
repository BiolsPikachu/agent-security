package com.agentsecurity.start.dto.a2a;

import java.util.Map;

public record A2AMessageResponseDto(
        String traceId,
        String runId,
        String messageId,
        String decision,
        int riskScore,
        String reason,
        boolean accepted,
        boolean published,
        Map<String, Object> output
) {
}
