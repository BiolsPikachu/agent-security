package com.agentsecurity.start.storage;

import com.agentsecurity.common.scan.ScanReport;
import com.agentsecurity.storage.api.ScanReportStore;

import java.util.List;
import java.util.Optional;

public class ReplicatedScanReportStore implements ScanReportStore {

    private final ScanReportStore primary;
    private final ScanReportStore secondary;

    public ReplicatedScanReportStore(ScanReportStore primary, ScanReportStore secondary) {
        this.primary = primary;
        this.secondary = secondary;
    }

    @Override
    public void save(ScanReport report) {
        RuntimeException first = null;
        try {
            primary.save(report);
        } catch (RuntimeException exception) {
            first = exception;
        }

        try {
            secondary.save(report);
        } catch (RuntimeException exception) {
            if (first != null) {
                first.addSuppressed(exception);
                throw first;
            }
            throw exception;
        }

        if (first != null) {
            throw first;
        }
    }

    @Override
    public Optional<ScanReport> findByReportId(String reportId) {
        Optional<ScanReport> report = primary.findByReportId(reportId);
        return report.isPresent() ? report : secondary.findByReportId(reportId);
    }

    @Override
    public List<ScanReport> listRecent(int limit) {
        List<ScanReport> reports = primary.listRecent(limit);
        return reports.isEmpty() ? secondary.listRecent(limit) : reports;
    }
}
