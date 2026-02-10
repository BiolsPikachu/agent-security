-- Agent Security 控制平面 MySQL 建表脚本
-- 覆盖：平台连接、Agent 注册、MCP 扫描任务、MCP 扫描任务运行记录
-- 建议 MySQL 8.0+

CREATE TABLE IF NOT EXISTS agent_security_platform_connections (
    connection_id VARCHAR(128) PRIMARY KEY,
    tenant_id VARCHAR(128) NOT NULL,
    name VARCHAR(255) NOT NULL,
    platform_type VARCHAR(64) NOT NULL,
    adapter_plugin_id VARCHAR(128) NOT NULL,
    base_url VARCHAR(1024) NOT NULL,
    auth_type VARCHAR(64) NOT NULL,
    enabled TINYINT(1) NOT NULL,
    description TEXT,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    last_sync_at DATETIME(3) NOT NULL,
    default_headers_json LONGTEXT,
    auth_config_json LONGTEXT,
    tags_json LONGTEXT,
    payload_json LONGTEXT NOT NULL,
    INDEX idx_platform_tenant_updated (tenant_id, updated_at),
    INDEX idx_platform_updated (updated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS agent_security_agent_registrations (
    agent_id VARCHAR(128) PRIMARY KEY,
    tenant_id VARCHAR(128) NOT NULL,
    connection_id VARCHAR(128) NOT NULL,
    external_agent_id VARCHAR(128) NOT NULL,
    agent_name VARCHAR(255) NOT NULL,
    runtime_type VARCHAR(64) NOT NULL,
    enabled TINYINT(1) NOT NULL,
    labels_json LONGTEXT,
    metadata_json LONGTEXT,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    last_seen_at DATETIME(3) NOT NULL,
    payload_json LONGTEXT NOT NULL,
    INDEX idx_agent_tenant_updated (tenant_id, updated_at),
    INDEX idx_agent_connection_updated (connection_id, updated_at),
    INDEX idx_agent_updated (updated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS agent_security_mcp_scan_tasks (
    task_id VARCHAR(128) PRIMARY KEY,
    tenant_id VARCHAR(128) NOT NULL,
    name VARCHAR(255) NOT NULL,
    connection_id VARCHAR(128) NOT NULL,
    agent_id VARCHAR(128) NOT NULL,
    mode VARCHAR(32) NOT NULL,
    enabled TINYINT(1) NOT NULL,
    interval_seconds INT NOT NULL,
    risk_threshold INT NOT NULL,
    auto_remediation TINYINT(1) NOT NULL,
    description TEXT,
    tags_json LONGTEXT,
    schema_tools_json LONGTEXT,
    runtime_probes_json LONGTEXT,
    next_run_at DATETIME(3) NOT NULL,
    last_run_at DATETIME(3) NOT NULL,
    last_run_id VARCHAR(128) NOT NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    payload_json LONGTEXT NOT NULL,
    INDEX idx_mcp_task_tenant_updated (tenant_id, updated_at),
    INDEX idx_mcp_task_enabled_next (enabled, next_run_at),
    INDEX idx_mcp_task_agent_updated (agent_id, updated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS agent_security_mcp_scan_task_runs (
    run_id VARCHAR(128) PRIMARY KEY,
    task_id VARCHAR(128) NOT NULL,
    tenant_id VARCHAR(128) NOT NULL,
    triggered_by VARCHAR(128) NOT NULL,
    status VARCHAR(32) NOT NULL,
    decision VARCHAR(32) NOT NULL,
    total_risk_score INT NOT NULL,
    finding_count INT NOT NULL,
    report_id VARCHAR(128) NOT NULL,
    message TEXT,
    summary_json LONGTEXT,
    started_at DATETIME(3) NOT NULL,
    finished_at DATETIME(3) NOT NULL,
    payload_json LONGTEXT NOT NULL,
    INDEX idx_mcp_run_task_started (task_id, started_at),
    INDEX idx_mcp_run_tenant_started (tenant_id, started_at),
    INDEX idx_mcp_run_started (started_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
