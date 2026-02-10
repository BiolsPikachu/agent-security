package com.agentsecurity.storage.memory;

import com.agentsecurity.storage.api.IdempotencyStore;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryIdempotencyStore implements IdempotencyStore {

    private final ConcurrentHashMap<String, Instant> keyExpiry = new ConcurrentHashMap<>();

    @Override
    public boolean putIfAbsent(String key, Duration ttl) {
        cleanupExpired();
        Instant expiry = Instant.now().plus(ttl == null ? Duration.ofMinutes(5) : ttl);
        return keyExpiry.putIfAbsent(key, expiry) == null;
    }

    @Override
    public boolean contains(String key) {
        Instant expiry = keyExpiry.get(key);
        if (expiry == null) {
            return false;
        }
        if (expiry.isBefore(Instant.now())) {
            keyExpiry.remove(key, expiry);
            return false;
        }
        return true;
    }

    private void cleanupExpired() {
        Instant now = Instant.now();
        keyExpiry.entrySet().removeIf(entry -> entry.getValue().isBefore(now));
    }
}
