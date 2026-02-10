package com.agentsecurity.storage.api;

import com.agentsecurity.common.control.AgentRegistration;

import java.util.Collection;
import java.util.Optional;

public interface AgentRegistrationStore {

    void upsert(AgentRegistration agentRegistration);

    Optional<AgentRegistration> findById(String agentId);

    Collection<AgentRegistration> findByTenant(String tenantId);

    Collection<AgentRegistration> findByConnectionId(String connectionId);

    Collection<AgentRegistration> findAll();

    boolean delete(String agentId);
}
