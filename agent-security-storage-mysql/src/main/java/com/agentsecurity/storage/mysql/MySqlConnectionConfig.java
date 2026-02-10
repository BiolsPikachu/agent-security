package com.agentsecurity.storage.mysql;

import java.util.regex.Pattern;

public record MySqlConnectionConfig(
        boolean enabled,
        String jdbcUrl,
        String username,
        String password,
        String driverClassName,
        boolean autoCreateTables,
        String platformConnectionTable,
        String agentRegistrationTable,
        String mcpTaskTable,
        String mcpTaskRunTable
) {

    private static final Pattern TABLE_NAME_PATTERN = Pattern.compile("^[A-Za-z0-9_]+$");

    public MySqlConnectionConfig {
        jdbcUrl = jdbcUrl == null ? "" : jdbcUrl;
        username = username == null ? "root" : username;
        password = password == null ? "" : password;
        driverClassName = driverClassName == null || driverClassName.isBlank()
                ? "com.mysql.cj.jdbc.Driver"
                : driverClassName;
        platformConnectionTable = defaultTable(platformConnectionTable, "agent_security_platform_connections");
        agentRegistrationTable = defaultTable(agentRegistrationTable, "agent_security_agent_registrations");
        mcpTaskTable = defaultTable(mcpTaskTable, "agent_security_mcp_scan_tasks");
        mcpTaskRunTable = defaultTable(mcpTaskRunTable, "agent_security_mcp_scan_task_runs");
    }

    private static String defaultTable(String value, String defaultName) {
        if (value == null || value.isBlank()) {
            return defaultName;
        }
        String normalized = value.trim();
        if (!TABLE_NAME_PATTERN.matcher(normalized).matches()) {
            throw new IllegalArgumentException("invalid mysql table name: " + value);
        }
        return normalized;
    }
}
