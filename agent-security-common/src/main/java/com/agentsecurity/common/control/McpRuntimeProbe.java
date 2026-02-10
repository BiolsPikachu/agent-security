package com.agentsecurity.common.control;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public record McpRuntimeProbe(
        String serverName,
        String toolName,
        Map<String, Object> sampleRequest,
        String sampleResponse
) {

    public McpRuntimeProbe {
        serverName = serverName == null || serverName.isBlank() ? "unknown-server" : serverName;
        toolName = toolName == null || toolName.isBlank() ? "unknown-tool" : toolName;
        sampleRequest = sampleRequest == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(sampleRequest));
        sampleResponse = sampleResponse == null ? "" : sampleResponse;
    }
}
