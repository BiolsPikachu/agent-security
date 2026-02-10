package com.agentsecurity.storage.api;

import com.agentsecurity.common.tool.ToolDefinition;

import java.util.Collection;
import java.util.Optional;

public interface ToolDefinitionStore {

    void upsert(ToolDefinition definition);

    Optional<ToolDefinition> findByName(String name);

    Collection<ToolDefinition> findAll();
}
