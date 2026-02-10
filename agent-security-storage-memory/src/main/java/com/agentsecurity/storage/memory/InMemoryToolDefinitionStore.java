package com.agentsecurity.storage.memory;

import com.agentsecurity.common.tool.ToolDefinition;
import com.agentsecurity.storage.api.ToolDefinitionStore;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryToolDefinitionStore implements ToolDefinitionStore {

    private final Map<String, ToolDefinition> definitions = new ConcurrentHashMap<>();

    @Override
    public void upsert(ToolDefinition definition) {
        definitions.put(definition.name(), definition);
    }

    @Override
    public Optional<ToolDefinition> findByName(String name) {
        return Optional.ofNullable(definitions.get(name));
    }

    @Override
    public Collection<ToolDefinition> findAll() {
        return definitions.values();
    }
}
