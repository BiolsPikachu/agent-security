package com.agentsecurity.storage.api;

import java.time.Duration;

public interface IdempotencyStore {

    boolean putIfAbsent(String key, Duration ttl);

    boolean contains(String key);
}
