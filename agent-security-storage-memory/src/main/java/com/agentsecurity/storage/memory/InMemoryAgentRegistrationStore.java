package com.agentsecurity.storage.memory;

import com.agentsecurity.common.control.AgentRegistration;
import com.agentsecurity.storage.api.AgentRegistrationStore;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryAgentRegistrationStore implements AgentRegistrationStore {

    private final Map<String, AgentRegistration> store = new ConcurrentHashMap<>();

    @Override
    public void upsert(AgentRegistration agentRegistration) {
        store.put(agentRegistration.agentId(), agentRegistration);
    }

    @Override
    public Optional<AgentRegistration> findById(String agentId) {
        return Optional.ofNullable(store.get(agentId));
    }

    @Override
    public Collection<AgentRegistration> findByTenant(String tenantId) {
        Collection<AgentRegistration> result = new ArrayList<>();
        for (AgentRegistration agent : store.values()) {
            if (agent.tenantId().equalsIgnoreCase(tenantId)) {
                result.add(agent);
            }
        }
        return result.stream().sorted(Comparator.comparing(AgentRegistration::updatedAt).reversed()).toList();
    }

    @Override
    public Collection<AgentRegistration> findByConnectionId(String connectionId) {
        Collection<AgentRegistration> result = new ArrayList<>();
        for (AgentRegistration agent : store.values()) {
            if (agent.connectionId().equalsIgnoreCase(connectionId)) {
                result.add(agent);
            }
        }
        return result.stream().sorted(Comparator.comparing(AgentRegistration::updatedAt).reversed()).toList();
    }

    @Override
    public Collection<AgentRegistration> findAll() {
        return store.values().stream().sorted(Comparator.comparing(AgentRegistration::updatedAt).reversed()).toList();
    }

    @Override
    public boolean delete(String agentId) {
        return store.remove(agentId) != null;
    }
}
