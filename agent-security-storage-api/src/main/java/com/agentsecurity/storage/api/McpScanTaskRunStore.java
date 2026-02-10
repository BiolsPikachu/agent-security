package com.agentsecurity.storage.api;

import com.agentsecurity.common.control.McpScanTaskRun;

import java.util.Collection;

public interface McpScanTaskRunStore {

    void append(McpScanTaskRun run, int taskHistoryLimit, int tenantHistoryLimit);

    Collection<McpScanTaskRun> findByTaskId(String taskId, int limit);

    Collection<McpScanTaskRun> findByTenant(String tenantId, int limit);
}
