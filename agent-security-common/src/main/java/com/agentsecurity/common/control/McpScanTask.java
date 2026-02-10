package com.agentsecurity.common.control;

import com.agentsecurity.common.mcp.McpToolDescriptor;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record McpScanTask(
        String taskId,
        String tenantId,
        String name,
        String connectionId,
        String agentId,
        McpTaskMode mode,
        boolean enabled,
        int intervalSeconds,
        int riskThreshold,
        boolean autoRemediation,
        String description,
        Map<String, String> tags,
        List<McpToolDescriptor> schemaTools,
        List<McpRuntimeProbe> runtimeProbes,
        Instant nextRunAt,
        Instant lastRunAt,
        String lastRunId,
        Instant createdAt,
        Instant updatedAt
) {

    public McpScanTask {
        taskId = taskId == null || taskId.isBlank() ? UUID.randomUUID().toString() : taskId;
        tenantId = tenantId == null || tenantId.isBlank() ? "default-tenant" : tenantId;
        name = name == null || name.isBlank() ? "mcp-task-" + taskId.substring(0, 8) : name;
        connectionId = connectionId == null ? "" : connectionId;
        agentId = agentId == null ? "" : agentId;
        mode = mode == null ? McpTaskMode.FULL : mode;
        intervalSeconds = intervalSeconds <= 0 ? 300 : intervalSeconds;
        riskThreshold = Math.max(0, Math.min(100, riskThreshold <= 0 ? 70 : riskThreshold));
        description = description == null ? "" : description;
        tags = tags == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(tags));
        schemaTools = schemaTools == null ? List.of() : List.copyOf(schemaTools);
        runtimeProbes = runtimeProbes == null ? List.of() : List.copyOf(runtimeProbes);
        createdAt = createdAt == null ? Instant.now() : createdAt;
        updatedAt = updatedAt == null ? createdAt : updatedAt;
        nextRunAt = nextRunAt == null ? createdAt : nextRunAt;
        lastRunAt = lastRunAt == null ? Instant.EPOCH : lastRunAt;
        lastRunId = lastRunId == null ? "" : lastRunId;
    }
}
