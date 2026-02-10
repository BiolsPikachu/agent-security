package com.agentsecurity.start.security;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public record AuthPrincipal(
        String authType,
        String subject,
        String userId,
        String tenantId,
        String agentId,
        Set<String> roles,
        Set<String> allowedTools,
        Set<String> allowedSkills,
        Set<String> allowedAgents,
        Map<String, String> attributes
) {

    public AuthPrincipal {
        authType = authType == null ? "anonymous" : authType;
        subject = subject == null ? "anonymous" : subject;
        userId = userId == null ? subject : userId;
        roles = normalizeSet(roles);
        allowedTools = normalizeSet(allowedTools);
        allowedSkills = normalizeSet(allowedSkills);
        allowedAgents = normalizeSet(allowedAgents);
        attributes = attributes == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new HashMap<>(attributes));
    }

    public static AuthPrincipal anonymous() {
        return new AuthPrincipal(
                "anonymous",
                "anonymous",
                "anonymous",
                null,
                null,
                Set.of("anonymous"),
                Set.of(),
                Set.of(),
                Set.of(),
                Map.of()
        );
    }

    public boolean hasAnyRole(Iterable<String> requiredRoles) {
        if (requiredRoles == null) {
            return true;
        }
        for (String role : requiredRoles) {
            if (role == null || role.isBlank()) {
                continue;
            }
            if (roles.contains(role.trim().toLowerCase())) {
                return true;
            }
        }
        return false;
    }

    public String attribute(String key) {
        if (key == null) {
            return null;
        }
        return attributes.get(key);
    }

    private static Set<String> normalizeSet(Set<String> values) {
        if (values == null || values.isEmpty()) {
            return Collections.emptySet();
        }
        Set<String> normalized = new HashSet<>();
        for (String value : values) {
            if (value == null) {
                continue;
            }
            String normalizedValue = value.trim().toLowerCase();
            if (!normalizedValue.isBlank()) {
                normalized.add(normalizedValue);
            }
        }
        return Collections.unmodifiableSet(normalized);
    }
}
