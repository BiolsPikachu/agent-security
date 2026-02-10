package com.agentsecurity.storage.doris;

import com.agentsecurity.common.scan.ScanReport;
import com.agentsecurity.storage.api.ScanReportStore;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class DorisScanReportStore implements ScanReportStore {

    private final DorisJdbcClient jdbcClient;
    private final DorisConnectionConfig config;
    private final ObjectMapper objectMapper;

    public DorisScanReportStore(DorisJdbcClient jdbcClient,
                                DorisConnectionConfig config,
                                ObjectMapper objectMapper) {
        this.jdbcClient = jdbcClient;
        this.config = config;
        this.objectMapper = objectMapper;
        ensureSchema();
    }

    @Override
    public void save(ScanReport report) {
        String sql = "INSERT INTO " + config.reportTable()
                + " (report_id, tenant_id, started_at, finished_at, status, total_risk_score, finding_count, report_json) VALUES (?,?,?,?,?,?,?,?)";
        try (var connection = jdbcClient.getConnection();
             var statement = connection.prepareStatement(sql)) {
            statement.setString(1, report.reportId());
            statement.setString(2, report.tenantId());
            statement.setTimestamp(3, Timestamp.from(report.startedAt()));
            statement.setTimestamp(4, Timestamp.from(report.finishedAt()));
            statement.setString(5, report.status().name());
            statement.setInt(6, report.totalRiskScore());
            statement.setInt(7, report.findingCount());
            statement.setString(8, objectMapper.writeValueAsString(report));
            statement.executeUpdate();
        } catch (Exception exception) {
            throw new RuntimeException("failed to save scan report into doris", exception);
        }
    }

    @Override
    public Optional<ScanReport> findByReportId(String reportId) {
        String sql = "SELECT report_json FROM " + config.reportTable() + " WHERE report_id = ? LIMIT 1";
        try (var connection = jdbcClient.getConnection();
             var statement = connection.prepareStatement(sql)) {
            statement.setString(1, reportId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return Optional.of(objectMapper.readValue(resultSet.getString("report_json"), ScanReport.class));
                }
                return Optional.empty();
            }
        } catch (Exception exception) {
            throw new RuntimeException("failed to query scan report by id from doris", exception);
        }
    }

    @Override
    public List<ScanReport> listRecent(int limit) {
        String sql = "SELECT report_json FROM " + config.reportTable() + " ORDER BY started_at DESC LIMIT ?";
        try (var connection = jdbcClient.getConnection();
             var statement = connection.prepareStatement(sql)) {
            statement.setInt(1, Math.max(1, limit));
            try (ResultSet resultSet = statement.executeQuery()) {
                List<ScanReport> reports = new ArrayList<>();
                while (resultSet.next()) {
                    reports.add(objectMapper.readValue(resultSet.getString("report_json"), ScanReport.class));
                }
                return reports;
            }
        } catch (Exception exception) {
            throw new RuntimeException("failed to query recent scan reports from doris", exception);
        }
    }

    private void ensureSchema() {
        if (!config.autoCreateTables()) {
            return;
        }
        String sql = "CREATE TABLE IF NOT EXISTS " + config.reportTable() + " ("
                + "report_id VARCHAR(128),"
                + "tenant_id VARCHAR(128),"
                + "started_at DATETIME(3),"
                + "finished_at DATETIME(3),"
                + "status VARCHAR(32),"
                + "total_risk_score INT,"
                + "finding_count INT,"
                + "report_json STRING"
                + ")";
        try (var connection = jdbcClient.getConnection();
             var statement = connection.createStatement()) {
            statement.execute(sql);
        } catch (Exception ignored) {
            // schema can be pre-created externally in production
        }
    }
}
