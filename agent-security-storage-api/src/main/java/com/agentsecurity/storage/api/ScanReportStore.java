package com.agentsecurity.storage.api;

import com.agentsecurity.common.scan.ScanReport;

import java.util.List;
import java.util.Optional;

public interface ScanReportStore {

    void save(ScanReport report);

    Optional<ScanReport> findByReportId(String reportId);

    List<ScanReport> listRecent(int limit);
}
