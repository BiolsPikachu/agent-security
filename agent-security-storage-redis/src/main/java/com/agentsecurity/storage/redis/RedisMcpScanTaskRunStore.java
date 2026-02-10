package com.agentsecurity.storage.redis;

import com.agentsecurity.common.control.McpScanTaskRun;
import com.agentsecurity.storage.api.McpScanTaskRunStore;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

public class RedisMcpScanTaskRunStore implements McpScanTaskRunStore {

    private static final String KEY_PREFIX = "control:mcp:task:run:";
    private static final String TASK_LIST_PREFIX = "control:mcp:task:run:list:";
    private static final String TENANT_LIST_PREFIX = "control:mcp:tenant:run:list:";

    private final RedisRespClient redisClient;
    private final ObjectMapper objectMapper;

    public RedisMcpScanTaskRunStore(RedisRespClient redisClient, ObjectMapper objectMapper) {
        this.redisClient = redisClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public void append(McpScanTaskRun run, int taskHistoryLimit, int tenantHistoryLimit) {
        try {
            redisClient.set(KEY_PREFIX + run.runId(), objectMapper.writeValueAsString(run));

            int safeTaskLimit = Math.max(1, taskHistoryLimit);
            String taskListKey = TASK_LIST_PREFIX + run.taskId();
            redisClient.rpush(taskListKey, run.runId());
            redisClient.ltrim(taskListKey, -safeTaskLimit, -1);

            int safeTenantLimit = Math.max(1, tenantHistoryLimit);
            String tenantListKey = TENANT_LIST_PREFIX + run.tenantId();
            redisClient.rpush(tenantListKey, run.runId());
            redisClient.ltrim(tenantListKey, -safeTenantLimit, -1);
        } catch (Exception exception) {
            throw new RuntimeException("failed to write mcp task run into redis", exception);
        }
    }

    @Override
    public Collection<McpScanTaskRun> findByTaskId(String taskId, int limit) {
        int safeLimit = Math.max(1, limit);
        List<String> runIds = redisClient.lrangeStrings(TASK_LIST_PREFIX + taskId, -safeLimit, -1);
        return resolveRuns(runIds);
    }

    @Override
    public Collection<McpScanTaskRun> findByTenant(String tenantId, int limit) {
        int safeLimit = Math.max(1, limit);
        List<String> runIds = redisClient.lrangeStrings(TENANT_LIST_PREFIX + tenantId, -safeLimit, -1);
        return resolveRuns(runIds);
    }

    private Collection<McpScanTaskRun> resolveRuns(List<String> runIds) {
        if (runIds == null || runIds.isEmpty()) {
            return List.of();
        }
        List<String> reversed = new ArrayList<>(runIds);
        Collections.reverse(reversed);

        Collection<McpScanTaskRun> runs = new ArrayList<>();
        for (String runId : reversed) {
            readRun(runId).ifPresent(runs::add);
        }
        return runs;
    }

    private Optional<McpScanTaskRun> readRun(String runId) {
        try {
            String value = redisClient.getString(KEY_PREFIX + runId);
            if (value == null || value.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(value, McpScanTaskRun.class));
        } catch (Exception exception) {
            throw new RuntimeException("failed to read mcp task run from redis", exception);
        }
    }
}
