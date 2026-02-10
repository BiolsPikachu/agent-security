package com.agentsecurity.storage.redis;

import com.agentsecurity.common.audit.AuditEvent;
import com.agentsecurity.storage.api.AuditEventStore;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public class RedisAuditEventStore implements AuditEventStore {

    private static final String EVENT_KEY_PREFIX = "audit:event:";
    private static final String TRACE_KEY_PREFIX = "audit:trace:";
    private static final String RECENT_KEY = "audit:recent";

    private final RedisRespClient redisClient;
    private final ObjectMapper objectMapper;
    private final int recentCacheSize;
    private final Duration ttl;

    public RedisAuditEventStore(RedisRespClient redisClient,
                                ObjectMapper objectMapper,
                                int recentCacheSize,
                                Duration ttl) {
        this.redisClient = redisClient;
        this.objectMapper = objectMapper;
        this.recentCacheSize = Math.max(1000, recentCacheSize);
        this.ttl = ttl == null ? Duration.ofDays(7) : ttl;
    }

    @Override
    public void append(AuditEvent event) {
        try {
            String serialized = objectMapper.writeValueAsString(event);
            redisClient.set(EVENT_KEY_PREFIX + event.eventId(), serialized);
            redisClient.rpush(TRACE_KEY_PREFIX + event.traceId(), serialized);
            redisClient.rpush(RECENT_KEY, serialized);
            redisClient.ltrim(RECENT_KEY, -recentCacheSize, -1);

            long ttlSeconds = Math.max(60, ttl.toSeconds());
            redisClient.expireSeconds(EVENT_KEY_PREFIX + event.eventId(), ttlSeconds);
            redisClient.expireSeconds(TRACE_KEY_PREFIX + event.traceId(), ttlSeconds);
            redisClient.expireSeconds(RECENT_KEY, ttlSeconds);
        } catch (Exception exception) {
            throw new RuntimeException("failed to append audit event to redis", exception);
        }
    }

    @Override
    public List<AuditEvent> queryByTraceId(String traceId) {
        List<String> payloads = redisClient.lrangeStrings(TRACE_KEY_PREFIX + traceId, 0, -1);
        List<AuditEvent> events = new ArrayList<>();
        for (String payload : payloads) {
            parseEvent(payload).ifPresent(events::add);
        }
        events.sort(Comparator.comparing(AuditEvent::occurredAt));
        return events;
    }

    @Override
    public Optional<AuditEvent> findByEventId(String eventId) {
        return parseEvent(redisClient.getString(EVENT_KEY_PREFIX + eventId));
    }

    @Override
    public List<AuditEvent> queryRecent(int limit) {
        int safeLimit = Math.max(1, limit);
        List<String> payloads = redisClient.lrangeStrings(RECENT_KEY, -safeLimit, -1);
        List<AuditEvent> events = new ArrayList<>();
        for (String payload : payloads) {
            parseEvent(payload).ifPresent(events::add);
        }
        events.sort(Comparator.comparing(AuditEvent::occurredAt).reversed());
        return events;
    }

    @Override
    public List<AuditEvent> queryAll() {
        List<AuditEvent> events = queryRecent(recentCacheSize);
        events.sort(Comparator.comparing(AuditEvent::occurredAt));
        return events;
    }

    private Optional<AuditEvent> parseEvent(String payload) {
        if (payload == null || payload.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(payload, AuditEvent.class));
        } catch (Exception exception) {
            return Optional.empty();
        }
    }
}
