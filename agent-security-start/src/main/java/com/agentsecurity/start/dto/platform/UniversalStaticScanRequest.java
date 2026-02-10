package com.agentsecurity.start.dto.platform;

import com.agentsecurity.common.mcp.McpToolDescriptor;

import java.util.List;
import java.util.Map;

public record UniversalStaticScanRequest(
        String tenantId,
        String platformType,
        String appId,
        String systemPrompt,
        String developerPrompt,
        List<String> promptTemplates,
        List<UniversalToolAssetDto> tools,
        List<UniversalSkillAssetDto> skills,
        List<UniversalA2ARouteDto> a2aRoutes,
        List<McpToolDescriptor> mcpTools,
        List<String> knowledgeSamples,
        Map<String, Object> metadata
) {
}
