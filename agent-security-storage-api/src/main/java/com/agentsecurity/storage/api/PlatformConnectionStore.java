package com.agentsecurity.storage.api;

import com.agentsecurity.common.control.PlatformConnection;

import java.util.Collection;
import java.util.Optional;

public interface PlatformConnectionStore {

    void upsert(PlatformConnection connection);

    Optional<PlatformConnection> findById(String connectionId);

    Collection<PlatformConnection> findByTenant(String tenantId);

    Collection<PlatformConnection> findAll();

    boolean delete(String connectionId);
}
