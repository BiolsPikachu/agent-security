package com.agentsecurity.storage.redis;

public record RedisConnectionConfig(
        String host,
        int port,
        String password,
        int database,
        int timeoutMillis
) {

    public RedisConnectionConfig {
        host = host == null || host.isBlank() ? "127.0.0.1" : host;
        port = port <= 0 ? 6379 : port;
        password = password == null ? "" : password;
        database = Math.max(0, database);
        timeoutMillis = timeoutMillis <= 0 ? 1500 : timeoutMillis;
    }
}
