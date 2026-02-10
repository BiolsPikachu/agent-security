package com.agentsecurity.storage.memory;

import com.agentsecurity.common.scan.ScanReport;
import com.agentsecurity.storage.api.ScanReportStore;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryScanReportStore implements ScanReportStore {

    private final ConcurrentHashMap<String, ScanReport> reports = new ConcurrentHashMap<>();

    @Override
    public void save(ScanReport report) {
        reports.put(report.reportId(), report);
    }

    @Override
    public Optional<ScanReport> findByReportId(String reportId) {
        return Optional.ofNullable(reports.get(reportId));
    }

    @Override
    public List<ScanReport> listRecent(int limit) {
        int safeLimit = Math.max(1, limit);
        return reports.values().stream()
                .sorted(Comparator.comparing(ScanReport::startedAt).reversed())
                .limit(safeLimit)
                .toList();
    }
}
