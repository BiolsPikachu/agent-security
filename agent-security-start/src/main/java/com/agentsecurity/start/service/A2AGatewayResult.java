package com.agentsecurity.start.service;

import com.agentsecurity.common.policy.PolicyDecision;

import java.util.Map;

public record A2AGatewayResult(
        String traceId,
        String runId,
        String messageId,
        PolicyDecision decision,
        boolean accepted,
        boolean published,
        Map<String, Object> output
) {
}
