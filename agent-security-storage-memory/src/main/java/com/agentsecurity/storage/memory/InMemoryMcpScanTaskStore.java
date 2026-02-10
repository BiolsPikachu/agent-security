package com.agentsecurity.storage.memory;

import com.agentsecurity.common.control.McpScanTask;
import com.agentsecurity.storage.api.McpScanTaskStore;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryMcpScanTaskStore implements McpScanTaskStore {

    private final Map<String, McpScanTask> store = new ConcurrentHashMap<>();

    @Override
    public void upsert(McpScanTask task) {
        store.put(task.taskId(), task);
    }

    @Override
    public Optional<McpScanTask> findById(String taskId) {
        return Optional.ofNullable(store.get(taskId));
    }

    @Override
    public Collection<McpScanTask> findByTenant(String tenantId) {
        Collection<McpScanTask> result = new ArrayList<>();
        for (McpScanTask task : store.values()) {
            if (task.tenantId().equalsIgnoreCase(tenantId)) {
                result.add(task);
            }
        }
        return result.stream().sorted(Comparator.comparing(McpScanTask::updatedAt).reversed()).toList();
    }

    @Override
    public Collection<McpScanTask> findEnabled() {
        return store.values().stream()
                .filter(McpScanTask::enabled)
                .sorted(Comparator.comparing(McpScanTask::nextRunAt))
                .toList();
    }

    @Override
    public Collection<McpScanTask> findAll() {
        return store.values().stream().sorted(Comparator.comparing(McpScanTask::updatedAt).reversed()).toList();
    }

    @Override
    public boolean delete(String taskId) {
        return store.remove(taskId) != null;
    }
}
