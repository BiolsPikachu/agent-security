package com.agentsecurity.storage.redis;

import com.agentsecurity.common.control.AgentRegistration;
import com.agentsecurity.storage.api.AgentRegistrationStore;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;

public class RedisAgentRegistrationStore implements AgentRegistrationStore {

    private static final String KEY_PREFIX = "control:agent:";
    private static final String INDEX_ALL = "control:agent:all";
    private static final String INDEX_TENANT_PREFIX = "control:agent:tenant:";
    private static final String INDEX_CONNECTION_PREFIX = "control:agent:connection:";

    private final RedisRespClient redisClient;
    private final ObjectMapper objectMapper;

    public RedisAgentRegistrationStore(RedisRespClient redisClient, ObjectMapper objectMapper) {
        this.redisClient = redisClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public void upsert(AgentRegistration agentRegistration) {
        try {
            Optional<AgentRegistration> existing = findById(agentRegistration.agentId());
            if (existing.isPresent()) {
                AgentRegistration current = existing.get();
                if (!current.tenantId().equalsIgnoreCase(agentRegistration.tenantId())) {
                    redisClient.srem(INDEX_TENANT_PREFIX + current.tenantId(), agentRegistration.agentId());
                }
                if (!current.connectionId().equalsIgnoreCase(agentRegistration.connectionId())) {
                    redisClient.srem(INDEX_CONNECTION_PREFIX + current.connectionId(), agentRegistration.agentId());
                }
            }

            redisClient.set(KEY_PREFIX + agentRegistration.agentId(), objectMapper.writeValueAsString(agentRegistration));
            redisClient.sadd(INDEX_ALL, agentRegistration.agentId());
            redisClient.sadd(INDEX_TENANT_PREFIX + agentRegistration.tenantId(), agentRegistration.agentId());
            redisClient.sadd(INDEX_CONNECTION_PREFIX + agentRegistration.connectionId(), agentRegistration.agentId());
        } catch (Exception exception) {
            throw new RuntimeException("failed to write agent registration into redis", exception);
        }
    }

    @Override
    public Optional<AgentRegistration> findById(String agentId) {
        try {
            String value = redisClient.getString(KEY_PREFIX + agentId);
            if (value == null || value.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(value, AgentRegistration.class));
        } catch (Exception exception) {
            throw new RuntimeException("failed to read agent registration from redis", exception);
        }
    }

    @Override
    public Collection<AgentRegistration> findByTenant(String tenantId) {
        Set<String> ids = redisClient.smembers(INDEX_TENANT_PREFIX + tenantId);
        Collection<AgentRegistration> result = new ArrayList<>();
        for (String id : ids) {
            findById(id).ifPresent(result::add);
        }
        return result;
    }

    @Override
    public Collection<AgentRegistration> findByConnectionId(String connectionId) {
        Set<String> ids = redisClient.smembers(INDEX_CONNECTION_PREFIX + connectionId);
        Collection<AgentRegistration> result = new ArrayList<>();
        for (String id : ids) {
            findById(id).ifPresent(result::add);
        }
        return result;
    }

    @Override
    public Collection<AgentRegistration> findAll() {
        Set<String> ids = redisClient.smembers(INDEX_ALL);
        Collection<AgentRegistration> result = new ArrayList<>();
        for (String id : ids) {
            findById(id).ifPresent(result::add);
        }
        return result;
    }

    @Override
    public boolean delete(String agentId) {
        Optional<AgentRegistration> existing = findById(agentId);
        existing.ifPresent(agent -> {
            redisClient.srem(INDEX_TENANT_PREFIX + agent.tenantId(), agentId);
            redisClient.srem(INDEX_CONNECTION_PREFIX + agent.connectionId(), agentId);
        });
        redisClient.srem(INDEX_ALL, agentId);
        return redisClient.del(KEY_PREFIX + agentId) > 0;
    }
}
