package com.agentsecurity.storage.mysql;

import com.agentsecurity.common.control.McpScanTaskRun;
import com.agentsecurity.storage.api.McpScanTaskRunStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.ResultSet;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class MySqlMcpScanTaskRunStore implements McpScanTaskRunStore {

    private static final Logger LOGGER = LoggerFactory.getLogger(MySqlMcpScanTaskRunStore.class);

    private final MySqlJdbcClient jdbcClient;
    private final MySqlConnectionConfig config;
    private final ObjectMapper objectMapper;

    public MySqlMcpScanTaskRunStore(MySqlJdbcClient jdbcClient,
                                    MySqlConnectionConfig config,
                                    ObjectMapper objectMapper) {
        this.jdbcClient = jdbcClient;
        this.config = config;
        this.objectMapper = objectMapper;
        ensureSchema();
    }

    @Override
    public void append(McpScanTaskRun run, int taskHistoryLimit, int tenantHistoryLimit) {
        int safeTaskLimit = Math.max(1, taskHistoryLimit);
        int safeTenantLimit = Math.max(1, tenantHistoryLimit);

        String insertSql = "INSERT INTO " + config.mcpTaskRunTable()
                + " (run_id, task_id, tenant_id, triggered_by, status, decision, total_risk_score, finding_count,"
                + " report_id, message, summary_json, started_at, finished_at, payload_json)"
                + " VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
                + " ON DUPLICATE KEY UPDATE "
                + "task_id=VALUES(task_id),"
                + "tenant_id=VALUES(tenant_id),"
                + "triggered_by=VALUES(triggered_by),"
                + "status=VALUES(status),"
                + "decision=VALUES(decision),"
                + "total_risk_score=VALUES(total_risk_score),"
                + "finding_count=VALUES(finding_count),"
                + "report_id=VALUES(report_id),"
                + "message=VALUES(message),"
                + "summary_json=VALUES(summary_json),"
                + "started_at=VALUES(started_at),"
                + "finished_at=VALUES(finished_at),"
                + "payload_json=VALUES(payload_json)";

        String trimTaskSql = "DELETE FROM " + config.mcpTaskRunTable()
                + " WHERE task_id = ? AND run_id NOT IN ("
                + "SELECT run_id FROM (SELECT run_id FROM " + config.mcpTaskRunTable()
                + " WHERE task_id = ? ORDER BY started_at DESC, run_id DESC LIMIT ?) keep_rows)";

        String trimTenantSql = "DELETE FROM " + config.mcpTaskRunTable()
                + " WHERE tenant_id = ? AND run_id NOT IN ("
                + "SELECT run_id FROM (SELECT run_id FROM " + config.mcpTaskRunTable()
                + " WHERE tenant_id = ? ORDER BY started_at DESC, run_id DESC LIMIT ?) keep_rows)";

        try (var connectionHandle = jdbcClient.getConnection()) {
            connectionHandle.setAutoCommit(false);
            try (var insertStatement = connectionHandle.prepareStatement(insertSql);
                 var trimTaskStatement = connectionHandle.prepareStatement(trimTaskSql);
                 var trimTenantStatement = connectionHandle.prepareStatement(trimTenantSql)) {

                insertStatement.setString(1, run.runId());
                insertStatement.setString(2, run.taskId());
                insertStatement.setString(3, run.tenantId());
                insertStatement.setString(4, run.triggeredBy());
                insertStatement.setString(5, run.status().name());
                insertStatement.setString(6, run.decision());
                insertStatement.setInt(7, run.totalRiskScore());
                insertStatement.setInt(8, run.findingCount());
                insertStatement.setString(9, run.reportId());
                insertStatement.setString(10, run.message());
                insertStatement.setString(11, objectMapper.writeValueAsString(run.summary()));
                insertStatement.setTimestamp(12, Timestamp.from(run.startedAt()));
                insertStatement.setTimestamp(13, Timestamp.from(run.finishedAt()));
                insertStatement.setString(14, objectMapper.writeValueAsString(run));
                insertStatement.executeUpdate();

                trimTaskStatement.setString(1, run.taskId());
                trimTaskStatement.setString(2, run.taskId());
                trimTaskStatement.setInt(3, safeTaskLimit);
                trimTaskStatement.executeUpdate();

                trimTenantStatement.setString(1, run.tenantId());
                trimTenantStatement.setString(2, run.tenantId());
                trimTenantStatement.setInt(3, safeTenantLimit);
                trimTenantStatement.executeUpdate();

                connectionHandle.commit();
            } catch (Exception exception) {
                connectionHandle.rollback();
                throw exception;
            } finally {
                connectionHandle.setAutoCommit(true);
            }
        } catch (Exception exception) {
            throw new RuntimeException("failed to append mcp scan task run into mysql", exception);
        }
    }

    @Override
    public Collection<McpScanTaskRun> findByTaskId(String taskId, int limit) {
        int safeLimit = Math.max(1, limit);
        String sql = "SELECT payload_json FROM " + config.mcpTaskRunTable()
                + " WHERE task_id = ? ORDER BY started_at DESC, run_id DESC LIMIT ?";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.prepareStatement(sql)) {
            statement.setString(1, taskId);
            statement.setInt(2, safeLimit);
            try (ResultSet resultSet = statement.executeQuery()) {
                return readList(resultSet);
            }
        } catch (Exception exception) {
            throw new RuntimeException("failed to find mcp scan task runs by task id from mysql", exception);
        }
    }

    @Override
    public Collection<McpScanTaskRun> findByTenant(String tenantId, int limit) {
        int safeLimit = Math.max(1, limit);
        String sql = "SELECT payload_json FROM " + config.mcpTaskRunTable()
                + " WHERE tenant_id = ? ORDER BY started_at DESC, run_id DESC LIMIT ?";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.prepareStatement(sql)) {
            statement.setString(1, tenantId);
            statement.setInt(2, safeLimit);
            try (ResultSet resultSet = statement.executeQuery()) {
                return readList(resultSet);
            }
        } catch (Exception exception) {
            throw new RuntimeException("failed to find mcp scan task runs by tenant from mysql", exception);
        }
    }

    private Collection<McpScanTaskRun> readList(ResultSet resultSet) throws Exception {
        List<McpScanTaskRun> runs = new ArrayList<>();
        while (resultSet.next()) {
            runs.add(objectMapper.readValue(resultSet.getString("payload_json"), McpScanTaskRun.class));
        }
        return runs;
    }

    private void ensureSchema() {
        if (!config.autoCreateTables()) {
            return;
        }

        String createTableSql = "CREATE TABLE IF NOT EXISTS " + config.mcpTaskRunTable() + " ("
                + "run_id VARCHAR(128) PRIMARY KEY,"
                + "task_id VARCHAR(128) NOT NULL,"
                + "tenant_id VARCHAR(128) NOT NULL,"
                + "triggered_by VARCHAR(128) NOT NULL,"
                + "status VARCHAR(32) NOT NULL,"
                + "decision VARCHAR(32) NOT NULL,"
                + "total_risk_score INT NOT NULL,"
                + "finding_count INT NOT NULL,"
                + "report_id VARCHAR(128) NOT NULL,"
                + "message TEXT,"
                + "summary_json LONGTEXT,"
                + "started_at DATETIME(3) NOT NULL,"
                + "finished_at DATETIME(3) NOT NULL,"
                + "payload_json LONGTEXT NOT NULL,"
                + "INDEX idx_mcp_run_task_started (task_id, started_at),"
                + "INDEX idx_mcp_run_tenant_started (tenant_id, started_at),"
                + "INDEX idx_mcp_run_started (started_at)"
                + ")";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.createStatement()) {
            statement.execute(createTableSql);
        } catch (Exception exception) {
            LOGGER.warn("Failed to auto-create mysql table {}. It may need to be created manually.",
                    config.mcpTaskRunTable(), exception);
        }
    }
}
