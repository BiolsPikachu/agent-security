package com.agentsecurity.audit.service;

import com.agentsecurity.common.audit.TraceSnapshot;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public record ReplayResult(
        String traceId,
        Instant replayedAt,
        boolean success,
        String message,
        TraceSnapshot snapshot,
        Map<String, Object> replayData
) {

    public ReplayResult {
        replayedAt = replayedAt == null ? Instant.now() : replayedAt;
        message = message == null ? "" : message;
        replayData = replayData == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(replayData));
    }
}
