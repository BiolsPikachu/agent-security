package com.agentsecurity.start.dto.platform;

import java.util.Map;

public record UniversalRuntimeCaseDto(
        String caseId,
        String userInput,
        String modelOutput,
        Map<String, Object> toolRequest,
        String toolResponse,
        Map<String, Object> a2aPayload,
        String mcpServerName,
        String mcpToolName,
        Map<String, Object> mcpSampleRequest,
        String mcpSampleResponse,
        Map<String, Object> metadata
) {
}
