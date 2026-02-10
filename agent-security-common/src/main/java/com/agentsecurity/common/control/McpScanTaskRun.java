package com.agentsecurity.common.control;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public record McpScanTaskRun(
        String runId,
        String taskId,
        String tenantId,
        String triggeredBy,
        McpScanTaskRunStatus status,
        String decision,
        int totalRiskScore,
        int findingCount,
        String reportId,
        String message,
        Map<String, Object> summary,
        Instant startedAt,
        Instant finishedAt
) {

    public McpScanTaskRun {
        runId = runId == null || runId.isBlank() ? UUID.randomUUID().toString() : runId;
        taskId = taskId == null ? "" : taskId;
        tenantId = tenantId == null || tenantId.isBlank() ? "default-tenant" : tenantId;
        triggeredBy = triggeredBy == null || triggeredBy.isBlank() ? "system" : triggeredBy;
        status = status == null ? McpScanTaskRunStatus.SUCCESS : status;
        decision = decision == null || decision.isBlank() ? "ALLOW" : decision;
        totalRiskScore = Math.max(0, Math.min(100, totalRiskScore));
        findingCount = Math.max(0, findingCount);
        reportId = reportId == null ? "" : reportId;
        message = message == null ? "" : message;
        summary = summary == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(summary));
        startedAt = startedAt == null ? Instant.now() : startedAt;
        finishedAt = finishedAt == null ? startedAt : finishedAt;
    }
}
