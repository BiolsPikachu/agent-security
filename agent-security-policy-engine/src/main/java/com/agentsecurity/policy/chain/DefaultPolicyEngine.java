package com.agentsecurity.policy.chain;

import com.agentsecurity.common.policy.DecisionAction;
import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyDecision;
import com.agentsecurity.policy.engine.PolicyEngine;
import com.agentsecurity.policy.rule.PolicyRule;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DefaultPolicyEngine implements PolicyEngine {

    private final PolicyRuleRegistry registry;

    public DefaultPolicyEngine(PolicyRuleRegistry registry) {
        this.registry = registry;
    }

    @Override
    public PolicyDecision evaluate(PolicyContext context) {
        List<String> hitRules = new ArrayList<>();
        PolicyDecision best = PolicyDecision.allow("no rule matched");

        for (PolicyRule rule : registry.snapshot()) {
            if (!rule.supports(context)) {
                continue;
            }
            PolicyDecision decision = rule.evaluate(context);
            if (decision == null || decision.action() == DecisionAction.ALLOW) {
                continue;
            }

            hitRules.add(rule.name());
            if (decision.action() == DecisionAction.BLOCK) {
                Map<String, Object> details = new HashMap<>(decision.details());
                details.put("hitRules", hitRules);
                return new PolicyDecision(
                        decision.action(),
                        decision.riskLevel(),
                        Math.max(decision.riskScore(), best.riskScore()),
                        decision.reason(),
                        details
                );
            }

            if (score(decision.action(), decision.riskScore()) > score(best.action(), best.riskScore())) {
                Map<String, Object> details = new HashMap<>(decision.details());
                details.put("hitRules", hitRules);
                best = new PolicyDecision(decision.action(), decision.riskLevel(), decision.riskScore(), decision.reason(), details);
            }
        }

        return best;
    }

    private int score(DecisionAction action, int riskScore) {
        int actionWeight = switch (action) {
            case ALLOW -> 0;
            case DEFER -> 1;
            case MASK -> 2;
            case ASK_USER -> 3;
            case BLOCK -> 4;
        };
        return actionWeight * 100 + riskScore;
    }
}
