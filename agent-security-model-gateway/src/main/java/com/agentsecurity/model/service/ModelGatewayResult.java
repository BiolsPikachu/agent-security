package com.agentsecurity.model.service;

import com.agentsecurity.common.model.ModelResponse;
import com.agentsecurity.common.policy.PolicyDecision;

public record ModelGatewayResult(String traceId, PolicyDecision policyDecision, ModelResponse response) {
}
