package com.agentsecurity.common.tool;

import com.agentsecurity.common.policy.RiskLevel;

import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

public record ToolDefinition(
        String name,
        String description,
        RiskLevel riskLevel,
        Set<String> allowedRoles,
        Set<String> requiredArguments,
        int timeoutMillis,
        int maxResponseBytes
) {

    public ToolDefinition {
        Objects.requireNonNull(name, "tool name cannot be null");
        description = description == null ? "" : description;
        riskLevel = riskLevel == null ? RiskLevel.MEDIUM : riskLevel;
        allowedRoles = allowedRoles == null ? Set.of() : Collections.unmodifiableSet(new HashSet<>(allowedRoles));
        requiredArguments = requiredArguments == null ? Set.of() : Collections.unmodifiableSet(new HashSet<>(requiredArguments));
        timeoutMillis = timeoutMillis <= 0 ? 3000 : timeoutMillis;
        maxResponseBytes = maxResponseBytes <= 0 ? 64 * 1024 : maxResponseBytes;
    }
}
