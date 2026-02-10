package com.agentsecurity.storage.redis;

import com.agentsecurity.storage.api.IdempotencyStore;

import java.time.Duration;

public class RedisIdempotencyStore implements IdempotencyStore {

    private static final String KEY_PREFIX = "idmp:";

    private final RedisRespClient redisClient;

    public RedisIdempotencyStore(RedisRespClient redisClient) {
        this.redisClient = redisClient;
    }

    @Override
    public boolean putIfAbsent(String key, Duration ttl) {
        String cacheKey = KEY_PREFIX + key;
        long ttlMillis = ttl == null ? Duration.ofMinutes(5).toMillis() : ttl.toMillis();
        return redisClient.setNxPx(cacheKey, "1", ttlMillis);
    }

    @Override
    public boolean contains(String key) {
        return redisClient.getString(KEY_PREFIX + key) != null;
    }
}
