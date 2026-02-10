package com.agentsecurity.start.dto.mcp;

import com.agentsecurity.common.mcp.McpToolDescriptor;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record McpSchemaScanRequest(
        @NotEmpty(message = "tools cannot be empty") List<McpToolDescriptor> tools
) {
}
