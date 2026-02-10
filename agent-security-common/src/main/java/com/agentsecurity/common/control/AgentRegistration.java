package com.agentsecurity.common.control;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public record AgentRegistration(
        String agentId,
        String tenantId,
        String connectionId,
        String externalAgentId,
        String agentName,
        String runtimeType,
        boolean enabled,
        Map<String, String> labels,
        Map<String, Object> metadata,
        Instant createdAt,
        Instant updatedAt,
        Instant lastSeenAt
) {

    public AgentRegistration {
        agentId = agentId == null || agentId.isBlank() ? UUID.randomUUID().toString() : agentId;
        tenantId = tenantId == null || tenantId.isBlank() ? "default-tenant" : tenantId;
        connectionId = connectionId == null ? "" : connectionId;
        externalAgentId = externalAgentId == null ? "" : externalAgentId;
        agentName = agentName == null || agentName.isBlank() ? "agent-" + agentId.substring(0, 8) : agentName;
        runtimeType = runtimeType == null || runtimeType.isBlank() ? "agent" : runtimeType;
        labels = labels == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(labels));
        metadata = metadata == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(metadata));
        createdAt = createdAt == null ? Instant.now() : createdAt;
        updatedAt = updatedAt == null ? createdAt : updatedAt;
        lastSeenAt = lastSeenAt == null ? Instant.EPOCH : lastSeenAt;
    }
}
