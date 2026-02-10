package com.agentsecurity.start.dto.platform;

import java.util.Map;

public record GenericPluginScanRequest(
        String tenantId,
        String platformType,
        String appId,
        Map<String, Object> payload
) {
}
