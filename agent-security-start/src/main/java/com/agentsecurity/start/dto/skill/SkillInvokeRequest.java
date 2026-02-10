package com.agentsecurity.start.dto.skill;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record SkillInvokeRequest(
        String traceId,
        String tenantId,
        String agentId,
        String sessionId,
        String userId,
        @NotBlank(message = "callerAgentId is required") String callerAgentId,
        String callerRole,
        Boolean confirmed,
        Map<String, Object> input,
        String idempotencyKey
) {
}
