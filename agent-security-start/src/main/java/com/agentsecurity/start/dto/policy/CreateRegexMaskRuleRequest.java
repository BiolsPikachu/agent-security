package com.agentsecurity.start.dto.policy;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record CreateRegexMaskRuleRequest(
        String name,
        Integer priority,
        Integer riskScore,
        String reason,
        List<String> phases,
        @NotEmpty(message = "regexList cannot be empty") List<String> regexList
) {
}
