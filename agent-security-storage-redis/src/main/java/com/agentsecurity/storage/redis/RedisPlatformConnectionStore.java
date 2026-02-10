package com.agentsecurity.storage.redis;

import com.agentsecurity.common.control.PlatformConnection;
import com.agentsecurity.storage.api.PlatformConnectionStore;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;

public class RedisPlatformConnectionStore implements PlatformConnectionStore {

    private static final String KEY_PREFIX = "control:platform:";
    private static final String INDEX_ALL = "control:platform:all";
    private static final String INDEX_TENANT_PREFIX = "control:platform:tenant:";

    private final RedisRespClient redisClient;
    private final ObjectMapper objectMapper;

    public RedisPlatformConnectionStore(RedisRespClient redisClient, ObjectMapper objectMapper) {
        this.redisClient = redisClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public void upsert(PlatformConnection connection) {
        try {
            Optional<PlatformConnection> existing = findById(connection.connectionId());
            if (existing.isPresent() && !existing.get().tenantId().equalsIgnoreCase(connection.tenantId())) {
                redisClient.srem(INDEX_TENANT_PREFIX + existing.get().tenantId(), connection.connectionId());
            }

            redisClient.set(KEY_PREFIX + connection.connectionId(), objectMapper.writeValueAsString(connection));
            redisClient.sadd(INDEX_ALL, connection.connectionId());
            redisClient.sadd(INDEX_TENANT_PREFIX + connection.tenantId(), connection.connectionId());
        } catch (Exception exception) {
            throw new RuntimeException("failed to write platform connection into redis", exception);
        }
    }

    @Override
    public Optional<PlatformConnection> findById(String connectionId) {
        try {
            String value = redisClient.getString(KEY_PREFIX + connectionId);
            if (value == null || value.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(value, PlatformConnection.class));
        } catch (Exception exception) {
            throw new RuntimeException("failed to read platform connection from redis", exception);
        }
    }

    @Override
    public Collection<PlatformConnection> findByTenant(String tenantId) {
        Set<String> ids = redisClient.smembers(INDEX_TENANT_PREFIX + tenantId);
        Collection<PlatformConnection> result = new ArrayList<>();
        for (String id : ids) {
            findById(id).ifPresent(result::add);
        }
        return result;
    }

    @Override
    public Collection<PlatformConnection> findAll() {
        Set<String> ids = redisClient.smembers(INDEX_ALL);
        Collection<PlatformConnection> result = new ArrayList<>();
        for (String id : ids) {
            findById(id).ifPresent(result::add);
        }
        return result;
    }

    @Override
    public boolean delete(String connectionId) {
        Optional<PlatformConnection> existing = findById(connectionId);
        existing.ifPresent(connection -> redisClient.srem(INDEX_TENANT_PREFIX + connection.tenantId(), connectionId));
        redisClient.srem(INDEX_ALL, connectionId);
        return redisClient.del(KEY_PREFIX + connectionId) > 0;
    }
}
