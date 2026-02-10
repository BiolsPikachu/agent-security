package com.agentsecurity.storage.redis;

import com.agentsecurity.common.control.McpScanTask;
import com.agentsecurity.storage.api.McpScanTaskStore;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;

public class RedisMcpScanTaskStore implements McpScanTaskStore {

    private static final String KEY_PREFIX = "control:mcp:task:";
    private static final String INDEX_ALL = "control:mcp:task:all";
    private static final String INDEX_ENABLED = "control:mcp:task:enabled";
    private static final String INDEX_TENANT_PREFIX = "control:mcp:task:tenant:";

    private final RedisRespClient redisClient;
    private final ObjectMapper objectMapper;

    public RedisMcpScanTaskStore(RedisRespClient redisClient, ObjectMapper objectMapper) {
        this.redisClient = redisClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public void upsert(McpScanTask task) {
        try {
            Optional<McpScanTask> existing = findById(task.taskId());
            if (existing.isPresent()) {
                McpScanTask current = existing.get();
                if (!current.tenantId().equalsIgnoreCase(task.tenantId())) {
                    redisClient.srem(INDEX_TENANT_PREFIX + current.tenantId(), task.taskId());
                }
                if (current.enabled() && !task.enabled()) {
                    redisClient.srem(INDEX_ENABLED, task.taskId());
                }
            }

            redisClient.set(KEY_PREFIX + task.taskId(), objectMapper.writeValueAsString(task));
            redisClient.sadd(INDEX_ALL, task.taskId());
            redisClient.sadd(INDEX_TENANT_PREFIX + task.tenantId(), task.taskId());
            if (task.enabled()) {
                redisClient.sadd(INDEX_ENABLED, task.taskId());
            } else {
                redisClient.srem(INDEX_ENABLED, task.taskId());
            }
        } catch (Exception exception) {
            throw new RuntimeException("failed to write mcp task into redis", exception);
        }
    }

    @Override
    public Optional<McpScanTask> findById(String taskId) {
        try {
            String value = redisClient.getString(KEY_PREFIX + taskId);
            if (value == null || value.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(value, McpScanTask.class));
        } catch (Exception exception) {
            throw new RuntimeException("failed to read mcp task from redis", exception);
        }
    }

    @Override
    public Collection<McpScanTask> findByTenant(String tenantId) {
        Set<String> ids = redisClient.smembers(INDEX_TENANT_PREFIX + tenantId);
        Collection<McpScanTask> tasks = new ArrayList<>();
        for (String id : ids) {
            findById(id).ifPresent(tasks::add);
        }
        return tasks;
    }

    @Override
    public Collection<McpScanTask> findEnabled() {
        Set<String> ids = redisClient.smembers(INDEX_ENABLED);
        Collection<McpScanTask> tasks = new ArrayList<>();
        for (String id : ids) {
            findById(id).ifPresent(tasks::add);
        }
        return tasks;
    }

    @Override
    public Collection<McpScanTask> findAll() {
        Set<String> ids = redisClient.smembers(INDEX_ALL);
        Collection<McpScanTask> tasks = new ArrayList<>();
        for (String id : ids) {
            findById(id).ifPresent(tasks::add);
        }
        return tasks;
    }

    @Override
    public boolean delete(String taskId) {
        Optional<McpScanTask> existing = findById(taskId);
        existing.ifPresent(task -> {
            redisClient.srem(INDEX_TENANT_PREFIX + task.tenantId(), taskId);
            redisClient.srem(INDEX_ENABLED, taskId);
        });
        redisClient.srem(INDEX_ALL, taskId);
        return redisClient.del(KEY_PREFIX + taskId) > 0;
    }
}
