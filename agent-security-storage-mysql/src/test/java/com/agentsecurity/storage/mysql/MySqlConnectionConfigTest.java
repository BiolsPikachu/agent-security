package com.agentsecurity.storage.mysql;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class MySqlConnectionConfigTest {

    @Test
    void shouldRejectInvalidTableName() {
        Assertions.assertThrows(IllegalArgumentException.class, () -> new MySqlConnectionConfig(
                true,
                "jdbc:mysql://localhost:3306/test",
                "root",
                "",
                "com.mysql.cj.jdbc.Driver",
                false,
                "agent_security_platform_connections;drop table users",
                "agent_security_agent_registrations",
                "agent_security_mcp_scan_tasks",
                "agent_security_mcp_scan_task_runs"
        ));
    }

    @Test
    void shouldAcceptValidTableNames() {
        MySqlConnectionConfig config = new MySqlConnectionConfig(
                true,
                "jdbc:mysql://localhost:3306/test",
                "root",
                "",
                "com.mysql.cj.jdbc.Driver",
                false,
                "agent_security_platform_connections",
                "agent_security_agent_registrations",
                "agent_security_mcp_scan_tasks",
                "agent_security_mcp_scan_task_runs"
        );

        Assertions.assertEquals("agent_security_platform_connections", config.platformConnectionTable());
    }
}
