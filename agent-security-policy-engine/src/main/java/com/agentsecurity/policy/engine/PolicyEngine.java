package com.agentsecurity.policy.engine;

import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyDecision;

public interface PolicyEngine {

    PolicyDecision evaluate(PolicyContext context);
}
