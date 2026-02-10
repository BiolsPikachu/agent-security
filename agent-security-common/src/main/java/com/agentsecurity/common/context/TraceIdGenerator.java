package com.agentsecurity.common.context;

import java.time.Instant;
import java.util.UUID;

public final class TraceIdGenerator {

    private TraceIdGenerator() {
    }

    public static String nextTraceId() {
        return Instant.now().toEpochMilli() + "-" + UUID.randomUUID();
    }
}
