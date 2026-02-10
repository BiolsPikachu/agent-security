package com.agentsecurity.storage.memory;

import com.agentsecurity.common.control.McpScanTaskRun;
import com.agentsecurity.storage.api.McpScanTaskRunStore;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryMcpScanTaskRunStore implements McpScanTaskRunStore {

    private final Map<String, Deque<McpScanTaskRun>> taskRuns = new ConcurrentHashMap<>();
    private final Map<String, Deque<McpScanTaskRun>> tenantRuns = new ConcurrentHashMap<>();

    @Override
    public void append(McpScanTaskRun run, int taskHistoryLimit, int tenantHistoryLimit) {
        appendToDeque(taskRuns.computeIfAbsent(run.taskId(), ignored -> new ArrayDeque<>()), run, taskHistoryLimit);
        appendToDeque(tenantRuns.computeIfAbsent(run.tenantId(), ignored -> new ArrayDeque<>()), run, tenantHistoryLimit);
    }

    @Override
    public Collection<McpScanTaskRun> findByTaskId(String taskId, int limit) {
        return readLimited(taskRuns.get(taskId), limit);
    }

    @Override
    public Collection<McpScanTaskRun> findByTenant(String tenantId, int limit) {
        return readLimited(tenantRuns.get(tenantId), limit);
    }

    private void appendToDeque(Deque<McpScanTaskRun> deque, McpScanTaskRun run, int limit) {
        int safeLimit = Math.max(1, limit);
        deque.addLast(run);
        while (deque.size() > safeLimit) {
            deque.removeFirst();
        }
    }

    private Collection<McpScanTaskRun> readLimited(Deque<McpScanTaskRun> deque, int limit) {
        if (deque == null || deque.isEmpty()) {
            return List.of();
        }
        int safeLimit = Math.max(1, limit);
        Collection<McpScanTaskRun> runs = new ArrayList<>(deque);
        return runs.stream()
                .sorted(Comparator.comparing(McpScanTaskRun::startedAt).reversed())
                .limit(safeLimit)
                .toList();
    }
}
