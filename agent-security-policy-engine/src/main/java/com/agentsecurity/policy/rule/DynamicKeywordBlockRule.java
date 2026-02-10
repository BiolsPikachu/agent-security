package com.agentsecurity.policy.rule;

import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyDecision;
import com.agentsecurity.common.policy.PolicyPhase;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public class DynamicKeywordBlockRule extends AbstractKeywordRule {

    private final String name;
    private final int priority;
    private final int riskScore;
    private final String reason;
    private final Set<PolicyPhase> supportedPhases;

    public DynamicKeywordBlockRule(String name,
                                   int priority,
                                   int riskScore,
                                   String reason,
                                   Collection<PolicyPhase> supportedPhases,
                                   Collection<String> keywords) {
        super(keywords);
        this.name = name;
        this.priority = priority;
        this.riskScore = riskScore;
        this.reason = reason == null || reason.isBlank() ? "dynamic keyword block rule hit" : reason;
        this.supportedPhases = supportedPhases == null || supportedPhases.isEmpty()
                ? EnumSet.of(PolicyPhase.INPUT, PolicyPhase.MODEL_REQUEST, PolicyPhase.MODEL_RESPONSE, PolicyPhase.TOOL_RESPONSE, PolicyPhase.OUTPUT)
                : EnumSet.copyOf(supportedPhases);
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
        if (!containsKeyword(context)) {
            return PolicyDecision.allow();
        }
        return PolicyDecision.block(riskScore, reason, Map.of("keywords", keywords(), "phases", supportedPhases));
    }
}
