package com.agentsecurity.start.service;

import com.agentsecurity.common.policy.RiskLevel;
import com.agentsecurity.common.tool.ToolDefinition;
import com.agentsecurity.start.dto.tool.ToolDefinitionUpsertRequest;
import com.agentsecurity.tool.registry.ToolRegistryService;

import java.util.Collection;
import java.util.Set;

public class ToolDefinitionManagementService {

    private final ToolRegistryService toolRegistryService;

    public ToolDefinitionManagementService(ToolRegistryService toolRegistryService) {
        this.toolRegistryService = toolRegistryService;
    }

    public void upsert(ToolDefinitionUpsertRequest request) {
        ToolDefinition definition = new ToolDefinition(
                request.name(),
                request.description(),
                request.riskLevel() == null ? RiskLevel.MEDIUM : request.riskLevel(),
                request.allowedRoles() == null ? Set.of("user", "service", "admin") : request.allowedRoles(),
                request.requiredArguments() == null ? Set.of() : request.requiredArguments(),
                request.timeoutMillis() == null ? 3000 : request.timeoutMillis(),
                request.maxResponseBytes() == null ? 65536 : request.maxResponseBytes()
        );
        toolRegistryService.register(definition);
    }

    public Collection<ToolDefinition> listAll() {
        return toolRegistryService.listAll();
    }
}
