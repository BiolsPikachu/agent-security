package com.agentsecurity.policy.rule;

import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyDecision;
import com.agentsecurity.common.policy.PolicyPhase;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public class DynamicRegexMaskRule implements PolicyRule {

    private final String name;
    private final int priority;
    private final int riskScore;
    private final String reason;
    private final Set<PolicyPhase> supportedPhases;
    private final Set<Pattern> patterns;

    public DynamicRegexMaskRule(String name,
                                int priority,
                                int riskScore,
                                String reason,
                                Collection<PolicyPhase> supportedPhases,
                                Collection<String> regexList) {
        this.name = name;
        this.priority = priority;
        this.riskScore = riskScore;
        this.reason = reason == null || reason.isBlank() ? "dynamic regex mask rule hit" : reason;
        this.supportedPhases = supportedPhases == null || supportedPhases.isEmpty()
                ? EnumSet.of(PolicyPhase.MODEL_REQUEST, PolicyPhase.MODEL_RESPONSE, PolicyPhase.TOOL_RESPONSE, PolicyPhase.OUTPUT)
                : EnumSet.copyOf(supportedPhases);
        this.patterns = regexList == null
                ? Set.of()
                : regexList.stream().map(Pattern::compile).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public int priority() {
        return priority;
    }

    @Override
    public boolean supports(PolicyContext context) {
        return supportedPhases.contains(context.phase());
    }

    @Override
    public PolicyDecision evaluate(PolicyContext context) {
        if (patterns.isEmpty()) {
            return PolicyDecision.allow();
        }
        String payload = context.payload().toString();
        for (Pattern pattern : patterns) {
            if (pattern.matcher(payload).find()) {
                return PolicyDecision.mask(riskScore, reason, Map.of("pattern", pattern.pattern(), "phases", supportedPhases));
            }
        }
        return PolicyDecision.allow();
    }
}
