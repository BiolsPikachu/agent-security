package com.agentsecurity.tool.registry;

import com.agentsecurity.common.tool.ToolDefinition;
import com.agentsecurity.storage.api.ToolDefinitionStore;

import java.util.Collection;
import java.util.Optional;

public class ToolRegistryService {

    private final ToolDefinitionStore store;

    public ToolRegistryService(ToolDefinitionStore store) {
        this.store = store;
    }

    public void register(ToolDefinition definition) {
        store.upsert(definition);
    }

    public Optional<ToolDefinition> resolve(String name) {
        return store.findByName(name);
    }

    public Collection<ToolDefinition> listAll() {
        return store.findAll();
    }
}
