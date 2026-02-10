package com.agentsecurity.policy.rule;

import com.agentsecurity.common.policy.PolicyContext;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public abstract class AbstractKeywordRule implements PolicyRule {

    private final Set<String> keywords;

    protected AbstractKeywordRule(Collection<String> keywords) {
        this.keywords = keywords.stream().map(keyword -> keyword.toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());
    }

    protected boolean containsKeyword(PolicyContext context) {
        String text = flattenPayload(context.payload());
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    protected Set<String> keywords() {
        return keywords;
    }

    private String flattenPayload(Map<String, Object> payload) {
        return payload.values().stream()
                .map(value -> value == null ? "" : value.toString())
                .collect(Collectors.joining(" "))
                .toLowerCase(Locale.ROOT);
    }
}
