package com.agentsecurity.storage.mysql;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class MySqlJdbcClient {

    private final MySqlConnectionConfig config;

    public MySqlJdbcClient(MySqlConnectionConfig config) {
        this.config = config;
        if (!config.enabled() || config.jdbcUrl().isBlank()) {
            return;
        }
        try {
            Class.forName(config.driverClassName());
        } catch (ClassNotFoundException exception) {
            throw new RuntimeException("failed to load mysql jdbc driver", exception);
        }
    }

    public Connection getConnection() throws SQLException {
        if (!config.enabled() || config.jdbcUrl().isBlank()) {
            throw new SQLException("mysql storage is disabled or jdbc url is empty");
        }
        return DriverManager.getConnection(config.jdbcUrl(), config.username(), config.password());
    }
}
