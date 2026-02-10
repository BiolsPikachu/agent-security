package com.agentsecurity.start.service.control;

import com.agentsecurity.common.control.PlatformConnection;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record PlatformSyncResult(
        PlatformConnection connection,
        String syncMode,
        int configuredApps,
        int syncedAgents,
        int skippedApps,
        int failedApps,
        int prunedAgents,
        List<Map<String, Object>> appResults,
        Instant syncedAt
) {
}
