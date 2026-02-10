package com.agentsecurity.start.dto.mcp;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record McpRuntimeScanRequest(
        @NotBlank(message = "serverName is required") String serverName,
        @NotBlank(message = "toolName is required") String toolName,
        Map<String, Object> sampleRequest,
        String sampleResponse
) {
}
