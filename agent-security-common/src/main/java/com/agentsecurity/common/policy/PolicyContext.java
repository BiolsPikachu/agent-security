package com.agentsecurity.common.policy;

import com.agentsecurity.common.context.TraceContext;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public record PolicyContext(
        TraceContext traceContext,
        PolicyPhase phase,
        String subject,
        Map<String, Object> payload,
        Instant evaluatedAt
) {

    public PolicyContext {
        Objects.requireNonNull(traceContext, "traceContext cannot be null");
        Objects.requireNonNull(phase, "phase cannot be null");
        payload = payload == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(payload));
        evaluatedAt = evaluatedAt == null ? Instant.now() : evaluatedAt;
    }

    public static PolicyContext of(TraceContext traceContext,
                                   PolicyPhase phase,
                                   String subject,
                                   Map<String, Object> payload) {
        return new PolicyContext(traceContext, phase, subject, payload, Instant.now());
    }
}
