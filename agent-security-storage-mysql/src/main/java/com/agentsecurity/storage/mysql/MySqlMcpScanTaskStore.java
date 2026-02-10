package com.agentsecurity.storage.mysql;

import com.agentsecurity.common.control.McpScanTask;
import com.agentsecurity.storage.api.McpScanTaskStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.ResultSet;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public class MySqlMcpScanTaskStore implements McpScanTaskStore {

    private static final Logger LOGGER = LoggerFactory.getLogger(MySqlMcpScanTaskStore.class);

    private final MySqlJdbcClient jdbcClient;
    private final MySqlConnectionConfig config;
    private final ObjectMapper objectMapper;

    public MySqlMcpScanTaskStore(MySqlJdbcClient jdbcClient,
                                 MySqlConnectionConfig config,
                                 ObjectMapper objectMapper) {
        this.jdbcClient = jdbcClient;
        this.config = config;
        this.objectMapper = objectMapper;
        ensureSchema();
    }

    @Override
    public void upsert(McpScanTask task) {
        String sql = "INSERT INTO " + config.mcpTaskTable()
                + " (task_id, tenant_id, name, connection_id, agent_id, mode, enabled, interval_seconds, risk_threshold,"
                + " auto_remediation, description, tags_json, schema_tools_json, runtime_probes_json, next_run_at,"
                + " last_run_at, last_run_id, created_at, updated_at, payload_json)"
                + " VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
                + " ON DUPLICATE KEY UPDATE "
                + "tenant_id=VALUES(tenant_id),"
                + "name=VALUES(name),"
                + "connection_id=VALUES(connection_id),"
                + "agent_id=VALUES(agent_id),"
                + "mode=VALUES(mode),"
                + "enabled=VALUES(enabled),"
                + "interval_seconds=VALUES(interval_seconds),"
                + "risk_threshold=VALUES(risk_threshold),"
                + "auto_remediation=VALUES(auto_remediation),"
                + "description=VALUES(description),"
                + "tags_json=VALUES(tags_json),"
                + "schema_tools_json=VALUES(schema_tools_json),"
                + "runtime_probes_json=VALUES(runtime_probes_json),"
                + "next_run_at=VALUES(next_run_at),"
                + "last_run_at=VALUES(last_run_at),"
                + "last_run_id=VALUES(last_run_id),"
                + "created_at=VALUES(created_at),"
                + "updated_at=VALUES(updated_at),"
                + "payload_json=VALUES(payload_json)";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.prepareStatement(sql)) {
            statement.setString(1, task.taskId());
            statement.setString(2, task.tenantId());
            statement.setString(3, task.name());
            statement.setString(4, task.connectionId());
            statement.setString(5, task.agentId());
            statement.setString(6, task.mode().name());
            statement.setBoolean(7, task.enabled());
            statement.setInt(8, task.intervalSeconds());
            statement.setInt(9, task.riskThreshold());
            statement.setBoolean(10, task.autoRemediation());
            statement.setString(11, task.description());
            statement.setString(12, objectMapper.writeValueAsString(task.tags()));
            statement.setString(13, objectMapper.writeValueAsString(task.schemaTools()));
            statement.setString(14, objectMapper.writeValueAsString(task.runtimeProbes()));
            statement.setTimestamp(15, Timestamp.from(task.nextRunAt()));
            statement.setTimestamp(16, Timestamp.from(task.lastRunAt()));
            statement.setString(17, task.lastRunId());
            statement.setTimestamp(18, Timestamp.from(task.createdAt()));
            statement.setTimestamp(19, Timestamp.from(task.updatedAt()));
            statement.setString(20, objectMapper.writeValueAsString(task));
            statement.executeUpdate();
        } catch (Exception exception) {
            throw new RuntimeException("failed to upsert mcp scan task into mysql", exception);
        }
    }

    @Override
    public Optional<McpScanTask> findById(String taskId) {
        String sql = "SELECT payload_json FROM " + config.mcpTaskTable() + " WHERE task_id = ? LIMIT 1";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.prepareStatement(sql)) {
            statement.setString(1, taskId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                return Optional.of(parsePayload(resultSet));
            }
        } catch (Exception exception) {
            throw new RuntimeException("failed to find mcp scan task by id from mysql", exception);
        }
    }

    @Override
    public Collection<McpScanTask> findByTenant(String tenantId) {
        String sql = "SELECT payload_json FROM " + config.mcpTaskTable()
                + " WHERE tenant_id = ? ORDER BY updated_at DESC";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.prepareStatement(sql)) {
            statement.setString(1, tenantId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return readList(resultSet);
            }
        } catch (Exception exception) {
            throw new RuntimeException("failed to find mcp scan tasks by tenant from mysql", exception);
        }
    }

    @Override
    public Collection<McpScanTask> findEnabled() {
        String sql = "SELECT payload_json FROM " + config.mcpTaskTable()
                + " WHERE enabled = 1 ORDER BY next_run_at ASC";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            return readList(resultSet);
        } catch (Exception exception) {
            throw new RuntimeException("failed to list enabled mcp scan tasks from mysql", exception);
        }
    }

    @Override
    public Collection<McpScanTask> findAll() {
        String sql = "SELECT payload_json FROM " + config.mcpTaskTable() + " ORDER BY updated_at DESC";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            return readList(resultSet);
        } catch (Exception exception) {
            throw new RuntimeException("failed to list mcp scan tasks from mysql", exception);
        }
    }

    @Override
    public boolean delete(String taskId) {
        String sql = "DELETE FROM " + config.mcpTaskTable() + " WHERE task_id = ?";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.prepareStatement(sql)) {
            statement.setString(1, taskId);
            return statement.executeUpdate() > 0;
        } catch (Exception exception) {
            throw new RuntimeException("failed to delete mcp scan task from mysql", exception);
        }
    }

    private Collection<McpScanTask> readList(ResultSet resultSet) throws Exception {
        List<McpScanTask> tasks = new ArrayList<>();
        while (resultSet.next()) {
            tasks.add(parsePayload(resultSet));
        }
        return tasks;
    }

    private McpScanTask parsePayload(ResultSet resultSet) throws Exception {
        return objectMapper.readValue(resultSet.getString("payload_json"), McpScanTask.class);
    }

    private void ensureSchema() {
        if (!config.autoCreateTables()) {
            return;
        }

        String createTableSql = "CREATE TABLE IF NOT EXISTS " + config.mcpTaskTable() + " ("
                + "task_id VARCHAR(128) PRIMARY KEY,"
                + "tenant_id VARCHAR(128) NOT NULL,"
                + "name VARCHAR(255) NOT NULL,"
                + "connection_id VARCHAR(128) NOT NULL,"
                + "agent_id VARCHAR(128) NOT NULL,"
                + "mode VARCHAR(32) NOT NULL,"
                + "enabled TINYINT(1) NOT NULL,"
                + "interval_seconds INT NOT NULL,"
                + "risk_threshold INT NOT NULL,"
                + "auto_remediation TINYINT(1) NOT NULL,"
                + "description TEXT,"
                + "tags_json LONGTEXT,"
                + "schema_tools_json LONGTEXT,"
                + "runtime_probes_json LONGTEXT,"
                + "next_run_at DATETIME(3) NOT NULL,"
                + "last_run_at DATETIME(3) NOT NULL,"
                + "last_run_id VARCHAR(128) NOT NULL,"
                + "created_at DATETIME(3) NOT NULL,"
                + "updated_at DATETIME(3) NOT NULL,"
                + "payload_json LONGTEXT NOT NULL,"
                + "INDEX idx_mcp_task_tenant_updated (tenant_id, updated_at),"
                + "INDEX idx_mcp_task_enabled_next (enabled, next_run_at),"
                + "INDEX idx_mcp_task_agent_updated (agent_id, updated_at)"
                + ")";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.createStatement()) {
            statement.execute(createTableSql);
        } catch (Exception exception) {
            LOGGER.warn("Failed to auto-create mysql table {}. It may need to be created manually.",
                    config.mcpTaskTable(), exception);
        }
    }
}
