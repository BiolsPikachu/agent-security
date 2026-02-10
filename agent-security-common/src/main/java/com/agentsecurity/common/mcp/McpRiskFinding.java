package com.agentsecurity.common.mcp;

import com.agentsecurity.common.policy.RiskLevel;

public record McpRiskFinding(
        String type,
        RiskLevel riskLevel,
        int riskScore,
        String message,
        String evidence
) {
}
