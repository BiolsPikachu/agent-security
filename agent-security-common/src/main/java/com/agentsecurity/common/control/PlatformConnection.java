package com.agentsecurity.common.control;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public record PlatformConnection(
        String connectionId,
        String tenantId,
        String name,
        String platformType,
        String adapterPluginId,
        String baseUrl,
        String authType,
        Map<String, String> defaultHeaders,
        Map<String, Object> authConfig,
        boolean enabled,
        String description,
        Map<String, String> tags,
        Instant createdAt,
        Instant updatedAt,
        Instant lastSyncAt
) {

    public PlatformConnection {
        connectionId = connectionId == null || connectionId.isBlank() ? UUID.randomUUID().toString() : connectionId;
        tenantId = tenantId == null || tenantId.isBlank() ? "default-tenant" : tenantId;
        name = name == null || name.isBlank() ? "platform-" + connectionId.substring(0, 8) : name;
        platformType = platformType == null || platformType.isBlank() ? "generic" : platformType;
        adapterPluginId = adapterPluginId == null ? "" : adapterPluginId;
        baseUrl = baseUrl == null ? "" : baseUrl;
        authType = authType == null || authType.isBlank() ? "api-key" : authType;
        defaultHeaders = defaultHeaders == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(defaultHeaders));
        authConfig = authConfig == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(authConfig));
        description = description == null ? "" : description;
        tags = tags == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(tags));
        createdAt = createdAt == null ? Instant.now() : createdAt;
        updatedAt = updatedAt == null ? createdAt : updatedAt;
        lastSyncAt = lastSyncAt == null ? Instant.EPOCH : lastSyncAt;
    }
}
