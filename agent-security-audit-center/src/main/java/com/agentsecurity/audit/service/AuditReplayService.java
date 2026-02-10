package com.agentsecurity.audit.service;

import com.agentsecurity.common.audit.TraceSnapshot;
import com.agentsecurity.storage.api.AuditEventStore;

import java.time.Instant;
import java.util.Map;

public class AuditReplayService {

    private final AuditEventStore auditEventStore;
    private final TraceReplayExecutor traceReplayExecutor;

    public AuditReplayService(AuditEventStore auditEventStore, TraceReplayExecutor traceReplayExecutor) {
        this.auditEventStore = auditEventStore;
        this.traceReplayExecutor = traceReplayExecutor;
    }

    public ReplayResult replay(String traceId) {
        TraceSnapshot snapshot = auditEventStore.snapshot(traceId);
        if (snapshot.events().isEmpty()) {
            return new ReplayResult(traceId, Instant.now(), false, "trace not found", snapshot, Map.of());
        }
        Map<String, Object> replayData = traceReplayExecutor.replay(snapshot);
        return new ReplayResult(traceId, Instant.now(), true, "replay completed", snapshot, replayData);
    }
}
