package com.agentsecurity.common.tool;

import com.agentsecurity.common.context.TraceContext;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public record ToolInvocationRequest(
        TraceContext traceContext,
        String callerRole,
        String toolName,
        Map<String, Object> arguments,
        String idempotencyKey
) {

    public ToolInvocationRequest {
        Objects.requireNonNull(traceContext, "traceContext cannot be null");
        callerRole = Objects.requireNonNullElse(callerRole, "user");
        Objects.requireNonNull(toolName, "toolName cannot be null");
        arguments = arguments == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(arguments));
        idempotencyKey = idempotencyKey == null || idempotencyKey.isBlank()
                ? traceContext.traceId() + ":" + toolName + ":" + arguments.hashCode()
                : idempotencyKey;
    }
}
