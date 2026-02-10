package com.agentsecurity.start.storage;

import com.agentsecurity.common.audit.AuditEvent;
import com.agentsecurity.storage.api.AuditEventStore;

import java.util.List;
import java.util.Optional;

public class ReplicatedAuditEventStore implements AuditEventStore {

    private final AuditEventStore primary;
    private final AuditEventStore secondary;

    public ReplicatedAuditEventStore(AuditEventStore primary, AuditEventStore secondary) {
        this.primary = primary;
        this.secondary = secondary;
    }

    @Override
    public void append(AuditEvent event) {
        RuntimeException first = null;
        try {
            primary.append(event);
        } catch (RuntimeException exception) {
            first = exception;
        }

        try {
            secondary.append(event);
        } catch (RuntimeException exception) {
            if (first != null) {
                first.addSuppressed(exception);
                throw first;
            }
            throw exception;
        }

        if (first != null) {
            throw first;
        }
    }

    @Override
    public List<AuditEvent> queryByTraceId(String traceId) {
        List<AuditEvent> events = primary.queryByTraceId(traceId);
        return events.isEmpty() ? secondary.queryByTraceId(traceId) : events;
    }

    @Override
    public Optional<AuditEvent> findByEventId(String eventId) {
        Optional<AuditEvent> event = primary.findByEventId(eventId);
        return event.isPresent() ? event : secondary.findByEventId(eventId);
    }

    @Override
    public List<AuditEvent> queryRecent(int limit) {
        List<AuditEvent> events = primary.queryRecent(limit);
        return events.isEmpty() ? secondary.queryRecent(limit) : events;
    }

    @Override
    public List<AuditEvent> queryAll() {
        List<AuditEvent> events = primary.queryAll();
        return events.isEmpty() ? secondary.queryAll() : events;
    }
}
