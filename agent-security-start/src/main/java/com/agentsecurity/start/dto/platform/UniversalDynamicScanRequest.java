package com.agentsecurity.start.dto.platform;

import java.util.List;
import java.util.Map;

public record UniversalDynamicScanRequest(
        String tenantId,
        String platformType,
        String appId,
        List<UniversalRuntimeCaseDto> cases,
        Map<String, Object> metadata
) {
}
