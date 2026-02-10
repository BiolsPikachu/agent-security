package com.agentsecurity.common.context;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public record TraceContext(
        String traceId,
        String tenantId,
        String agentId,
        String sessionId,
        String userId,
        Instant startedAt,
        Map<String, String> tags
) {

    public TraceContext {
        Objects.requireNonNull(traceId, "traceId cannot be null");
        startedAt = startedAt == null ? Instant.now() : startedAt;
        tags = tags == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(tags));
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private String traceId;
        private String tenantId;
        private String agentId;
        private String sessionId;
        private String userId;
        private Instant startedAt;
        private final Map<String, String> tags = new HashMap<>();

        public Builder traceId(String traceId) {
            this.traceId = traceId;
            return this;
        }

        public Builder tenantId(String tenantId) {
            this.tenantId = tenantId;
            return this;
        }

        public Builder agentId(String agentId) {
            this.agentId = agentId;
            return this;
        }

        public Builder sessionId(String sessionId) {
            this.sessionId = sessionId;
            return this;
        }

        public Builder userId(String userId) {
            this.userId = userId;
            return this;
        }

        public Builder startedAt(Instant startedAt) {
            this.startedAt = startedAt;
            return this;
        }

        public Builder tag(String key, String value) {
            this.tags.put(key, value);
            return this;
        }

        public TraceContext build() {
            return new TraceContext(
                    traceId == null ? TraceIdGenerator.nextTraceId() : traceId,
                    tenantId,
                    agentId,
                    sessionId,
                    userId,
                    startedAt,
                    tags
            );
        }
    }
}
