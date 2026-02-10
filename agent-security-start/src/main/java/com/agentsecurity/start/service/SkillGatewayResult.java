package com.agentsecurity.start.service;

import com.agentsecurity.common.policy.PolicyDecision;
import com.agentsecurity.common.skill.SkillInvocationResponse;

public record SkillGatewayResult(String traceId, String skillId, PolicyDecision decision, SkillInvocationResponse response) {
}
