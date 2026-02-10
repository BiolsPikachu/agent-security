package com.agentsecurity.common.scan;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ScanReport(
        String reportId,
        String tenantId,
        Instant startedAt,
        Instant finishedAt,
        ScanStatus status,
        int totalRiskScore,
        int findingCount,
        List<ScanFinding> findings,
        Map<String, Object> summary,
        Map<String, Object> metadata
) {

    public ScanReport {
        reportId = reportId == null || reportId.isBlank() ? UUID.randomUUID().toString() : reportId;
        tenantId = tenantId == null || tenantId.isBlank() ? "default-tenant" : tenantId;
        startedAt = startedAt == null ? Instant.now() : startedAt;
        finishedAt = finishedAt == null ? startedAt : finishedAt;
        status = status == null ? ScanStatus.SUCCESS : status;
        totalRiskScore = Math.max(0, Math.min(100, totalRiskScore));
        findings = findings == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(findings));
        findingCount = findingCount < 0 ? findings.size() : findingCount;
        summary = summary == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(summary));
        metadata = metadata == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(metadata));
    }
}
