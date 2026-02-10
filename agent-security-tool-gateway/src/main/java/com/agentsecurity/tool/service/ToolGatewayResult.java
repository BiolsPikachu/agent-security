package com.agentsecurity.tool.service;

import com.agentsecurity.common.policy.PolicyDecision;
import com.agentsecurity.common.tool.ToolInvocationResponse;

public record ToolGatewayResult(String traceId, PolicyDecision policyDecision, ToolInvocationResponse response) {
}
