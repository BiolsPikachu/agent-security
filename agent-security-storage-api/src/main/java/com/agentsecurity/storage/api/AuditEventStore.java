package com.agentsecurity.storage.api;

import com.agentsecurity.common.audit.AuditEvent;
import com.agentsecurity.common.audit.TraceSnapshot;

import java.util.List;
import java.util.Optional;

public interface AuditEventStore {

    void append(AuditEvent event);

    List<AuditEvent> queryByTraceId(String traceId);

    Optional<AuditEvent> findByEventId(String eventId);

    default List<AuditEvent> queryRecent(int limit) {
        return List.of();
    }

    default List<AuditEvent> queryAll() {
        return queryRecent(10_000);
    }

    default TraceSnapshot snapshot(String traceId) {
        return new TraceSnapshot(traceId, queryByTraceId(traceId));
    }
}
