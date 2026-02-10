package com.agentsecurity.start.dto.policy;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record CreateKeywordBlockRuleRequest(
        String name,
        Integer priority,
        Integer riskScore,
        String reason,
        List<String> phases,
        @NotEmpty(message = "keywords cannot be empty") List<String> keywords
) {
}
