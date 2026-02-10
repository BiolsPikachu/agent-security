package com.agentsecurity.storage.memory;

import com.agentsecurity.common.audit.AuditEvent;
import com.agentsecurity.storage.api.AuditEventStore;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public class InMemoryAuditEventStore implements AuditEventStore {

    private final ConcurrentHashMap<String, CopyOnWriteArrayList<AuditEvent>> eventsByTrace = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AuditEvent> eventsById = new ConcurrentHashMap<>();

    @Override
    public void append(AuditEvent event) {
        eventsById.put(event.eventId(), event);
        eventsByTrace.computeIfAbsent(event.traceId(), ignored -> new CopyOnWriteArrayList<>()).add(event);
    }

    @Override
    public List<AuditEvent> queryByTraceId(String traceId) {
        return eventsByTrace.getOrDefault(traceId, new CopyOnWriteArrayList<>()).stream()
                .sorted(Comparator.comparing(AuditEvent::occurredAt))
                .toList();
    }

    @Override
    public Optional<AuditEvent> findByEventId(String eventId) {
        return Optional.ofNullable(eventsById.get(eventId));
    }

    @Override
    public List<AuditEvent> queryRecent(int limit) {
        int safeLimit = Math.max(1, limit);
        return eventsById.values().stream()
                .sorted(Comparator.comparing(AuditEvent::occurredAt).reversed())
                .limit(safeLimit)
                .toList();
    }

    @Override
    public List<AuditEvent> queryAll() {
        return new ArrayList<>(eventsById.values());
    }
}
