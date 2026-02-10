package com.agentsecurity.storage.doris;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DorisJdbcClient {

    private final DorisConnectionConfig config;

    public DorisJdbcClient(DorisConnectionConfig config) {
        this.config = config;
        try {
            Class.forName(config.driverClassName());
        } catch (ClassNotFoundException exception) {
            throw new RuntimeException("failed to load doris jdbc driver", exception);
        }
    }

    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(config.jdbcUrl(), config.username(), config.password());
    }
}
