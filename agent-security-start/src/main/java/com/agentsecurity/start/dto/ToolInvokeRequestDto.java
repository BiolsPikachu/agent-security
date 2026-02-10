package com.agentsecurity.start.dto;

import java.util.Map;

public record ToolInvokeRequestDto(
        String traceId,
        String tenantId,
        String agentId,
        String sessionId,
        String userId,
        String callerRole,
        Boolean confirmed,
        String idempotencyKey,
        Map<String, Object> arguments
) {
}
