package com.agentsecurity.common.skill;

import com.agentsecurity.common.context.TraceContext;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public record SkillInvocationRequest(
        TraceContext traceContext,
        String callerAgentId,
        String callerRole,
        String skillId,
        Map<String, Object> input,
        String idempotencyKey
) {

    public SkillInvocationRequest {
        Objects.requireNonNull(traceContext, "traceContext cannot be null");
        callerAgentId = callerAgentId == null ? "unknown-agent" : callerAgentId;
        callerRole = callerRole == null ? "service" : callerRole;
        Objects.requireNonNull(skillId, "skillId cannot be null");
        input = input == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(input));
        idempotencyKey = idempotencyKey == null || idempotencyKey.isBlank()
                ? traceContext.traceId() + ":skill:" + skillId + ":" + input.hashCode()
                : idempotencyKey;
    }
}
