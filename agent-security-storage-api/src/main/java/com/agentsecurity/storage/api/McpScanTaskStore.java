package com.agentsecurity.storage.api;

import com.agentsecurity.common.control.McpScanTask;

import java.util.Collection;
import java.util.Optional;

public interface McpScanTaskStore {

    void upsert(McpScanTask task);

    Optional<McpScanTask> findById(String taskId);

    Collection<McpScanTask> findByTenant(String tenantId);

    Collection<McpScanTask> findEnabled();

    Collection<McpScanTask> findAll();

    boolean delete(String taskId);
}
