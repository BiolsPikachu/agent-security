package com.agentsecurity.common.audit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public record TraceSnapshot(String traceId, List<AuditEvent> events) {

    public TraceSnapshot {
        Objects.requireNonNull(traceId, "traceId cannot be null");
        events = events == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(events));
    }
}
