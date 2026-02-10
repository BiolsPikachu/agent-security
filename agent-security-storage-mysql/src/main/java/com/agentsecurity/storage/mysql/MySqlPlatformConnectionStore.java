package com.agentsecurity.storage.mysql;

import com.agentsecurity.common.control.PlatformConnection;
import com.agentsecurity.storage.api.PlatformConnectionStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.ResultSet;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public class MySqlPlatformConnectionStore implements PlatformConnectionStore {

    private static final Logger LOGGER = LoggerFactory.getLogger(MySqlPlatformConnectionStore.class);

    private final MySqlJdbcClient jdbcClient;
    private final MySqlConnectionConfig config;
    private final ObjectMapper objectMapper;

    public MySqlPlatformConnectionStore(MySqlJdbcClient jdbcClient,
                                        MySqlConnectionConfig config,
                                        ObjectMapper objectMapper) {
        this.jdbcClient = jdbcClient;
        this.config = config;
        this.objectMapper = objectMapper;
        ensureSchema();
    }

    @Override
    public void upsert(PlatformConnection connection) {
        String sql = "INSERT INTO " + config.platformConnectionTable()
                + " (connection_id, tenant_id, name, platform_type, adapter_plugin_id, base_url, auth_type, enabled,"
                + " description, created_at, updated_at, last_sync_at, default_headers_json, auth_config_json, tags_json, payload_json)"
                + " VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
                + " ON DUPLICATE KEY UPDATE "
                + "tenant_id=VALUES(tenant_id), "
                + "name=VALUES(name), "
                + "platform_type=VALUES(platform_type), "
                + "adapter_plugin_id=VALUES(adapter_plugin_id), "
                + "base_url=VALUES(base_url), "
                + "auth_type=VALUES(auth_type), "
                + "enabled=VALUES(enabled), "
                + "description=VALUES(description), "
                + "created_at=VALUES(created_at), "
                + "updated_at=VALUES(updated_at), "
                + "last_sync_at=VALUES(last_sync_at), "
                + "default_headers_json=VALUES(default_headers_json), "
                + "auth_config_json=VALUES(auth_config_json), "
                + "tags_json=VALUES(tags_json), "
                + "payload_json=VALUES(payload_json)";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.prepareStatement(sql)) {
            statement.setString(1, connection.connectionId());
            statement.setString(2, connection.tenantId());
            statement.setString(3, connection.name());
            statement.setString(4, connection.platformType());
            statement.setString(5, connection.adapterPluginId());
            statement.setString(6, connection.baseUrl());
            statement.setString(7, connection.authType());
            statement.setBoolean(8, connection.enabled());
            statement.setString(9, connection.description());
            statement.setTimestamp(10, Timestamp.from(connection.createdAt()));
            statement.setTimestamp(11, Timestamp.from(connection.updatedAt()));
            statement.setTimestamp(12, Timestamp.from(connection.lastSyncAt()));
            statement.setString(13, objectMapper.writeValueAsString(connection.defaultHeaders()));
            statement.setString(14, objectMapper.writeValueAsString(connection.authConfig()));
            statement.setString(15, objectMapper.writeValueAsString(connection.tags()));
            statement.setString(16, objectMapper.writeValueAsString(connection));
            statement.executeUpdate();
        } catch (Exception exception) {
            throw new RuntimeException("failed to upsert platform connection into mysql", exception);
        }
    }

    @Override
    public Optional<PlatformConnection> findById(String connectionId) {
        String sql = "SELECT payload_json FROM " + config.platformConnectionTable() + " WHERE connection_id = ? LIMIT 1";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.prepareStatement(sql)) {
            statement.setString(1, connectionId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                return Optional.of(parsePayload(resultSet));
            }
        } catch (Exception exception) {
            throw new RuntimeException("failed to find platform connection by id from mysql", exception);
        }
    }

    @Override
    public Collection<PlatformConnection> findByTenant(String tenantId) {
        String sql = "SELECT payload_json FROM " + config.platformConnectionTable()
                + " WHERE tenant_id = ? ORDER BY updated_at DESC";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.prepareStatement(sql)) {
            statement.setString(1, tenantId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return readList(resultSet);
            }
        } catch (Exception exception) {
            throw new RuntimeException("failed to find platform connections by tenant from mysql", exception);
        }
    }

    @Override
    public Collection<PlatformConnection> findAll() {
        String sql = "SELECT payload_json FROM " + config.platformConnectionTable() + " ORDER BY updated_at DESC";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            return readList(resultSet);
        } catch (Exception exception) {
            throw new RuntimeException("failed to list platform connections from mysql", exception);
        }
    }

    @Override
    public boolean delete(String connectionId) {
        String sql = "DELETE FROM " + config.platformConnectionTable() + " WHERE connection_id = ?";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.prepareStatement(sql)) {
            statement.setString(1, connectionId);
            return statement.executeUpdate() > 0;
        } catch (Exception exception) {
            throw new RuntimeException("failed to delete platform connection from mysql", exception);
        }
    }

    private Collection<PlatformConnection> readList(ResultSet resultSet) throws Exception {
        List<PlatformConnection> connections = new ArrayList<>();
        while (resultSet.next()) {
            connections.add(parsePayload(resultSet));
        }
        return connections;
    }

    private PlatformConnection parsePayload(ResultSet resultSet) throws Exception {
        return objectMapper.readValue(resultSet.getString("payload_json"), PlatformConnection.class);
    }

    private void ensureSchema() {
        if (!config.autoCreateTables()) {
            return;
        }
        String createTableSql = "CREATE TABLE IF NOT EXISTS " + config.platformConnectionTable() + " ("
                + "connection_id VARCHAR(128) PRIMARY KEY,"
                + "tenant_id VARCHAR(128) NOT NULL,"
                + "name VARCHAR(255) NOT NULL,"
                + "platform_type VARCHAR(64) NOT NULL,"
                + "adapter_plugin_id VARCHAR(128) NOT NULL,"
                + "base_url VARCHAR(1024) NOT NULL,"
                + "auth_type VARCHAR(64) NOT NULL,"
                + "enabled TINYINT(1) NOT NULL,"
                + "description TEXT,"
                + "created_at DATETIME(3) NOT NULL,"
                + "updated_at DATETIME(3) NOT NULL,"
                + "last_sync_at DATETIME(3) NOT NULL,"
                + "default_headers_json LONGTEXT,"
                + "auth_config_json LONGTEXT,"
                + "tags_json LONGTEXT,"
                + "payload_json LONGTEXT NOT NULL,"
                + "INDEX idx_platform_tenant_updated (tenant_id, updated_at),"
                + "INDEX idx_platform_updated (updated_at)"
                + ")";
        try (var connectionHandle = jdbcClient.getConnection();
             var statement = connectionHandle.createStatement()) {
            statement.execute(createTableSql);
        } catch (Exception exception) {
            LOGGER.warn("Failed to auto-create mysql table {}. It may need to be created manually.",
                    config.platformConnectionTable(), exception);
        }
    }
}
