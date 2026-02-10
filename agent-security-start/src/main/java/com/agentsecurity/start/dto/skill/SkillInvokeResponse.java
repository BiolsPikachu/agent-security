package com.agentsecurity.start.dto.skill;

import java.util.Map;

public record SkillInvokeResponse(
        String traceId,
        String skillId,
        String decision,
        int riskScore,
        String reason,
        boolean success,
        Map<String, Object> output,
        String errorCode,
        String errorMessage
) {
}
