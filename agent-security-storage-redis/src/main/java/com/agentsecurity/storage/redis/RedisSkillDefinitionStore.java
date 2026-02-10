package com.agentsecurity.storage.redis;

import com.agentsecurity.common.skill.SkillDefinition;
import com.agentsecurity.storage.api.SkillDefinitionStore;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;

public class RedisSkillDefinitionStore implements SkillDefinitionStore {

    private static final String INDEX_KEY = "skill:def:all";
    private static final String KEY_PREFIX = "skill:def:";

    private final RedisRespClient redisClient;
    private final ObjectMapper objectMapper;

    public RedisSkillDefinitionStore(RedisRespClient redisClient, ObjectMapper objectMapper) {
        this.redisClient = redisClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public void upsert(SkillDefinition definition) {
        try {
            String key = KEY_PREFIX + definition.skillId();
            redisClient.set(key, objectMapper.writeValueAsString(definition));
            redisClient.sadd(INDEX_KEY, definition.skillId());
        } catch (Exception exception) {
            throw new RuntimeException("failed to write skill definition to redis", exception);
        }
    }

    @Override
    public Optional<SkillDefinition> findBySkillId(String skillId) {
        try {
            String value = redisClient.getString(KEY_PREFIX + skillId);
            if (value == null || value.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(value, SkillDefinition.class));
        } catch (Exception exception) {
            throw new RuntimeException("failed to read skill definition from redis", exception);
        }
    }

    @Override
    public Collection<SkillDefinition> findAll() {
        Set<String> ids = redisClient.smembers(INDEX_KEY);
        Collection<SkillDefinition> definitions = new ArrayList<>();
        for (String id : ids) {
            findBySkillId(id).ifPresent(definitions::add);
        }
        return definitions;
    }

    @Override
    public boolean delete(String skillId) {
        redisClient.srem(INDEX_KEY, skillId);
        return redisClient.del(KEY_PREFIX + skillId) > 0;
    }
}
