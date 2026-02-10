package com.agentsecurity.start.dto.platform;

import com.agentsecurity.common.scan.ScanReport;

import java.util.Map;

public record RemediationSuggestRequest(
        String pluginId,
        String reportId,
        ScanReport inlineReport,
        Map<String, Object> options
) {
}
