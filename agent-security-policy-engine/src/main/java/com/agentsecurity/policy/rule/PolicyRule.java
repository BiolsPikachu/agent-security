package com.agentsecurity.policy.rule;

import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyDecision;

public interface PolicyRule {

    String name();

    int priority();

    boolean supports(PolicyContext context);

    PolicyDecision evaluate(PolicyContext context);
}
