package com.agentsecurity.storage.doris;

public record DorisConnectionConfig(
        String jdbcUrl,
        String username,
        String password,
        String driverClassName,
        boolean autoCreateTables,
        String auditTable,
        String reportTable
) {

    public DorisConnectionConfig {
        jdbcUrl = jdbcUrl == null ? "" : jdbcUrl;
        username = username == null ? "root" : username;
        password = password == null ? "" : password;
        driverClassName = driverClassName == null || driverClassName.isBlank()
                ? "com.mysql.cj.jdbc.Driver"
                : driverClassName;
        auditTable = auditTable == null || auditTable.isBlank() ? "agent_security_audit_events" : auditTable;
        reportTable = reportTable == null || reportTable.isBlank() ? "agent_security_scan_reports" : reportTable;
    }
}
