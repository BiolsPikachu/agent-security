package com.agentsecurity.common.mcp;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public record McpToolDescriptor(
        String serverName,
        String toolName,
        String description,
        Map<String, Object> inputSchema,
        Map<String, Object> metadata
) {

    public McpToolDescriptor {
        serverName = serverName == null ? "unknown-server" : serverName;
        Objects.requireNonNull(toolName, "toolName cannot be null");
        description = description == null ? "" : description;
        inputSchema = inputSchema == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(inputSchema));
        metadata = metadata == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(metadata));
    }
}
