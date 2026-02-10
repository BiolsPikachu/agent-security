package com.agentsecurity.start.dto.control;

import com.agentsecurity.common.control.McpRuntimeProbe;
import com.agentsecurity.common.mcp.McpToolDescriptor;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.util.List;
import java.util.Map;

public record ControlUpsertMcpScanTaskRequest(
        String taskId,
        String tenantId,
        @NotBlank(message = "name is required") String name,
        String connectionId,
        String agentId,
        String mode,
        Boolean enabled,
        @Min(value = 10, message = "intervalSeconds must be >= 10")
        @Max(value = 86400, message = "intervalSeconds must be <= 86400")
        Integer intervalSeconds,
        @Min(value = 0, message = "riskThreshold must be >= 0")
        @Max(value = 100, message = "riskThreshold must be <= 100")
        Integer riskThreshold,
        Boolean autoRemediation,
        String description,
        Map<String, String> tags,
        List<McpToolDescriptor> schemaTools,
        List<McpRuntimeProbe> runtimeProbes
) {
}
