package com.agentsecurity.audit.service;

import com.agentsecurity.common.audit.TraceSnapshot;
import com.agentsecurity.storage.api.AuditEventStore;

public class AuditQueryService {

    private final AuditEventStore auditEventStore;

    public AuditQueryService(AuditEventStore auditEventStore) {
        this.auditEventStore = auditEventStore;
    }

    public TraceSnapshot queryTrace(String traceId) {
        return auditEventStore.snapshot(traceId);
    }
}
