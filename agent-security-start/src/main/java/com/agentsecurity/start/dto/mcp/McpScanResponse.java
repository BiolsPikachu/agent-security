package com.agentsecurity.start.dto.mcp;

import com.agentsecurity.common.mcp.McpRiskFinding;

import java.util.List;

public record McpScanResponse(
        String scanType,
        int totalRiskScore,
        String decision,
        List<McpRiskFinding> findings
) {
}
