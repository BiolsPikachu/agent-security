package com.agentsecurity.start.dto.control;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record ControlUpsertPlatformConnectionRequest(
        String connectionId,
        String tenantId,
        @NotBlank(message = "name is required") String name,
        @NotBlank(message = "platformType is required") String platformType,
        String adapterPluginId,
        @Size(max = 1024, message = "baseUrl is too long") String baseUrl,
        String authType,
        Map<String, String> defaultHeaders,
        Map<String, Object> authConfig,
        Boolean enabled,
        String description,
        Map<String, String> tags
) {
}
