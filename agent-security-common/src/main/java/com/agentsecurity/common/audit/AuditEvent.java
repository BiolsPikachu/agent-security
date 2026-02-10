package com.agentsecurity.common.audit;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public record AuditEvent(
        String eventId,
        String traceId,
        Instant occurredAt,
        AuditEventType type,
        String source,
        Map<String, Object> payload
) {

    public AuditEvent {
        eventId = eventId == null || eventId.isBlank() ? UUID.randomUUID().toString() : eventId;
        Objects.requireNonNull(traceId, "traceId cannot be null");
        occurredAt = occurredAt == null ? Instant.now() : occurredAt;
        Objects.requireNonNull(type, "event type cannot be null");
        source = source == null ? "unknown" : source;
        payload = payload == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(payload));
    }

    public static AuditEvent of(String traceId, AuditEventType type, String source, Map<String, Object> payload) {
        return new AuditEvent(null, traceId, Instant.now(), type, source, payload);
    }
}
