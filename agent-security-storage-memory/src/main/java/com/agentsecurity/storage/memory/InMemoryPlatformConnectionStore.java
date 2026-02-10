package com.agentsecurity.storage.memory;

import com.agentsecurity.common.control.PlatformConnection;
import com.agentsecurity.storage.api.PlatformConnectionStore;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryPlatformConnectionStore implements PlatformConnectionStore {

    private final Map<String, PlatformConnection> store = new ConcurrentHashMap<>();

    @Override
    public void upsert(PlatformConnection connection) {
        store.put(connection.connectionId(), connection);
    }

    @Override
    public Optional<PlatformConnection> findById(String connectionId) {
        return Optional.ofNullable(store.get(connectionId));
    }

    @Override
    public Collection<PlatformConnection> findByTenant(String tenantId) {
        Collection<PlatformConnection> result = new ArrayList<>();
        for (PlatformConnection connection : store.values()) {
            if (connection.tenantId().equalsIgnoreCase(tenantId)) {
                result.add(connection);
            }
        }
        return result.stream().sorted(Comparator.comparing(PlatformConnection::updatedAt).reversed()).toList();
    }

    @Override
    public Collection<PlatformConnection> findAll() {
        return store.values().stream().sorted(Comparator.comparing(PlatformConnection::updatedAt).reversed()).toList();
    }

    @Override
    public boolean delete(String connectionId) {
        return store.remove(connectionId) != null;
    }
}
