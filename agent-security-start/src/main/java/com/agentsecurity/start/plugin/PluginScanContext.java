package com.agentsecurity.start.plugin;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public record PluginScanContext(
        String tenantId,
        String platformType,
        String appId,
        Map<String, Object> payload
) {

    public PluginScanContext {
        tenantId = tenantId == null ? "default-tenant" : tenantId;
        platformType = platformType == null ? "generic" : platformType;
        appId = appId == null ? "unknown-app" : appId;
        payload = payload == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(payload));
    }
}
