package com.agentsecurity.storage.mysql;

import com.agentsecurity.common.control.AgentRegistration;
import com.agentsecurity.storage.api.AgentRegistrationStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.ResultSet;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public class MySqlAgentRegistrationStore implements AgentRegistrationStore {

    private static final Logger LOGGER = LoggerFactory.getLogger(MySqlAgentRegistrationStore.class);

    private final MySqlJdbcClient jdbcClient;
    private final MySqlConnectionConfig config;
    private final ObjectMapper objectMapper;

    public MySqlAgentRegistrationStore(MySqlJdbcClient jdbcClient,
                                       MySqlConnectionConfig config,
                                       ObjectMapper objectMapper) {
        this.jdbcClient = jdbcClient;
        this.config = config;
        this.objectMapper = objectMapper;
        ensureSchema();
    }

    @Override
    public void upsert(AgentRegistration agentRegistration) {
        String sql = "INSERT INTO " + config.agentRegistrationTable()
                + " (agent_id, tenant_id, connection_id, external_agent_id, agent_name, runtime_type, enabled,"
                + " labels_json, metadata_json, created_at, updated_at, last_seen_at, payload_json)"
                + " VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)"
                + " ON DUPLICATE KEY UPDATE "
                + "tenant_id=VALUES(tenant_id),"
                + "connection_id=VALUES(connection_id),"
                + "external_agent_id=VALUES(external_agent_id),"
                + "agent_name=VALUES(agent_name),"
                + "runtime_type=VALUES(runtime_type),"
                + "enabled=VALUES(enabled),"
                + "labels_json=VALUES(labels_json),"
                + "metadata_json=VALUES(metadata_json),"
                + "created_at=VALUES(created_at),"
                + "updated_at=VALUES(updated_at),"
                + "last_seen_at=VALUES(last_seen_at),"
                + "payload_json=VALUES(payload_json)";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.prepareStatement(sql)) {
            statement.setString(1, agentRegistration.agentId());
            statement.setString(2, agentRegistration.tenantId());
            statement.setString(3, agentRegistration.connectionId());
            statement.setString(4, agentRegistration.externalAgentId());
            statement.setString(5, agentRegistration.agentName());
            statement.setString(6, agentRegistration.runtimeType());
            statement.setBoolean(7, agentRegistration.enabled());
            statement.setString(8, objectMapper.writeValueAsString(agentRegistration.labels()));
            statement.setString(9, objectMapper.writeValueAsString(agentRegistration.metadata()));
            statement.setTimestamp(10, Timestamp.from(agentRegistration.createdAt()));
            statement.setTimestamp(11, Timestamp.from(agentRegistration.updatedAt()));
            statement.setTimestamp(12, Timestamp.from(agentRegistration.lastSeenAt()));
            statement.setString(13, objectMapper.writeValueAsString(agentRegistration));
            statement.executeUpdate();
        } catch (Exception exception) {
            throw new RuntimeException("failed to upsert agent registration into mysql", exception);
        }
    }

    @Override
    public Optional<AgentRegistration> findById(String agentId) {
        String sql = "SELECT payload_json FROM " + config.agentRegistrationTable() + " WHERE agent_id = ? LIMIT 1";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.prepareStatement(sql)) {
            statement.setString(1, agentId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                return Optional.of(parsePayload(resultSet));
            }
        } catch (Exception exception) {
            throw new RuntimeException("failed to find agent registration by id from mysql", exception);
        }
    }

    @Override
    public Collection<AgentRegistration> findByTenant(String tenantId) {
        String sql = "SELECT payload_json FROM " + config.agentRegistrationTable()
                + " WHERE tenant_id = ? ORDER BY updated_at DESC";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.prepareStatement(sql)) {
            statement.setString(1, tenantId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return readList(resultSet);
            }
        } catch (Exception exception) {
            throw new RuntimeException("failed to find agent registrations by tenant from mysql", exception);
        }
    }

    @Override
    public Collection<AgentRegistration> findByConnectionId(String connectionId) {
        String sql = "SELECT payload_json FROM " + config.agentRegistrationTable()
                + " WHERE connection_id = ? ORDER BY updated_at DESC";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.prepareStatement(sql)) {
            statement.setString(1, connectionId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return readList(resultSet);
            }
        } catch (Exception exception) {
            throw new RuntimeException("failed to find agent registrations by connection id from mysql", exception);
        }
    }

    @Override
    public Collection<AgentRegistration> findAll() {
        String sql = "SELECT payload_json FROM " + config.agentRegistrationTable() + " ORDER BY updated_at DESC";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            return readList(resultSet);
        } catch (Exception exception) {
            throw new RuntimeException("failed to list agent registrations from mysql", exception);
        }
    }

    @Override
    public boolean delete(String agentId) {
        String sql = "DELETE FROM " + config.agentRegistrationTable() + " WHERE agent_id = ?";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.prepareStatement(sql)) {
            statement.setString(1, agentId);
            return statement.executeUpdate() > 0;
        } catch (Exception exception) {
            throw new RuntimeException("failed to delete agent registration from mysql", exception);
        }
    }

    private Collection<AgentRegistration> readList(ResultSet resultSet) throws Exception {
        List<AgentRegistration> registrations = new ArrayList<>();
        while (resultSet.next()) {
            registrations.add(parsePayload(resultSet));
        }
        return registrations;
    }

    private AgentRegistration parsePayload(ResultSet resultSet) throws Exception {
        return objectMapper.readValue(resultSet.getString("payload_json"), AgentRegistration.class);
    }

    private void ensureSchema() {
        if (!config.autoCreateTables()) {
            return;
        }

        String createTableSql = "CREATE TABLE IF NOT EXISTS " + config.agentRegistrationTable() + " ("
                + "agent_id VARCHAR(128) PRIMARY KEY,"
                + "tenant_id VARCHAR(128) NOT NULL,"
                + "connection_id VARCHAR(128) NOT NULL,"
                + "external_agent_id VARCHAR(128) NOT NULL,"
                + "agent_name VARCHAR(255) NOT NULL,"
                + "runtime_type VARCHAR(64) NOT NULL,"
                + "enabled TINYINT(1) NOT NULL,"
                + "labels_json LONGTEXT,"
                + "metadata_json LONGTEXT,"
                + "created_at DATETIME(3) NOT NULL,"
                + "updated_at DATETIME(3) NOT NULL,"
                + "last_seen_at DATETIME(3) NOT NULL,"
                + "payload_json LONGTEXT NOT NULL,"
                + "INDEX idx_agent_tenant_updated (tenant_id, updated_at),"
                + "INDEX idx_agent_connection_updated (connection_id, updated_at),"
                + "INDEX idx_agent_updated (updated_at)"
                + ")";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.createStatement()) {
            statement.execute(createTableSql);
        } catch (Exception exception) {
            LOGGER.warn("Failed to auto-create mysql table {}. It may need to be created manually.",
                    config.agentRegistrationTable(), exception);
        }
    }
}
