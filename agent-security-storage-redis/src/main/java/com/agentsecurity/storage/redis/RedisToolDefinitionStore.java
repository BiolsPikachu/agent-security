package com.agentsecurity.storage.redis;

import com.agentsecurity.common.tool.ToolDefinition;
import com.agentsecurity.storage.api.ToolDefinitionStore;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;

public class RedisToolDefinitionStore implements ToolDefinitionStore {

    private static final String INDEX_KEY = "tool:def:all";
    private static final String KEY_PREFIX = "tool:def:";

    private final RedisRespClient redisClient;
    private final ObjectMapper objectMapper;

    public RedisToolDefinitionStore(RedisRespClient redisClient, ObjectMapper objectMapper) {
        this.redisClient = redisClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public void upsert(ToolDefinition definition) {
        try {
            String key = KEY_PREFIX + definition.name();
            redisClient.set(key, objectMapper.writeValueAsString(definition));
            redisClient.sadd(INDEX_KEY, definition.name());
        } catch (Exception exception) {
            throw new RuntimeException("failed to write tool definition to redis", exception);
        }
    }

    @Override
    public Optional<ToolDefinition> findByName(String name) {
        try {
            String value = redisClient.getString(KEY_PREFIX + name);
            if (value == null || value.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(value, ToolDefinition.class));
        } catch (Exception exception) {
            throw new RuntimeException("failed to read tool definition from redis", exception);
        }
    }

    @Override
    public Collection<ToolDefinition> findAll() {
        Set<String> names = redisClient.smembers(INDEX_KEY);
        Collection<ToolDefinition> definitions = new ArrayList<>();
        for (String name : names) {
            findByName(name).ifPresent(definitions::add);
        }
        return definitions;
    }
}
