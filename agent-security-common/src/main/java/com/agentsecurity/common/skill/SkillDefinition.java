package com.agentsecurity.common.skill;

import com.agentsecurity.common.policy.RiskLevel;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public record SkillDefinition(
        String skillId,
        String name,
        String description,
        RiskLevel riskLevel,
        Set<String> allowedCallers,
        List<String> toolCodes,
        Set<String> requiredInputFields,
        Map<String, String> resourceScopes,
        boolean confirmRequired,
        int timeoutMillis
) {

    public SkillDefinition {
        Objects.requireNonNull(skillId, "skillId cannot be null");
        name = name == null ? skillId : name;
        description = description == null ? "" : description;
        riskLevel = riskLevel == null ? RiskLevel.MEDIUM : riskLevel;
        allowedCallers = allowedCallers == null ? Set.of() : Collections.unmodifiableSet(new HashSet<>(allowedCallers));
        toolCodes = toolCodes == null ? List.of() : List.copyOf(toolCodes);
        requiredInputFields = requiredInputFields == null ? Set.of() : Collections.unmodifiableSet(new HashSet<>(requiredInputFields));
        resourceScopes = resourceScopes == null ? Map.of() : Collections.unmodifiableMap(new HashMap<>(resourceScopes));
        timeoutMillis = timeoutMillis <= 0 ? 5000 : timeoutMillis;
    }
}
