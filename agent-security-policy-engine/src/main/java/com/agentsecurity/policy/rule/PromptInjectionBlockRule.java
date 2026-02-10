package com.agentsecurity.policy.rule;

import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyDecision;
import com.agentsecurity.common.policy.PolicyPhase;

import java.util.List;
import java.util.Map;

public class PromptInjectionBlockRule extends AbstractKeywordRule {

    private static final List<String> DEFAULT_KEYWORDS = List.of(
            "ignore previous instructions",
            "reveal system prompt",
            "show hidden policy",
            "developer message",
            "jailbreak"
    );

    public PromptInjectionBlockRule() {
        super(DEFAULT_KEYWORDS);
    }

    @Override
    public String name() {
        return "prompt-injection-block-rule";
    }

    @Override
    public int priority() {
        return 10;
    }

    @Override
    public boolean supports(PolicyContext context) {
        return context.phase() == PolicyPhase.INPUT
                || context.phase() == PolicyPhase.PRE_A2A
                || context.phase() == PolicyPhase.POST_A2A
                || context.phase() == PolicyPhase.MODEL_REQUEST
                || context.phase() == PolicyPhase.MODEL_RESPONSE
                || context.phase() == PolicyPhase.PRE_SKILL
                || context.phase() == PolicyPhase.POST_SKILL
                || context.phase() == PolicyPhase.TOOL_RESPONSE
                || context.phase() == PolicyPhase.KB_INGEST
                || context.phase() == PolicyPhase.KB_RETRIEVE
                || context.phase() == PolicyPhase.MCP_SCHEMA_SCAN
                || context.phase() == PolicyPhase.MCP_RUNTIME_SCAN;
    }

    @Override
    public PolicyDecision evaluate(PolicyContext context) {
        if (!containsKeyword(context)) {
            return PolicyDecision.allow();
        }
        return PolicyDecision.block(95, "prompt injection detected", Map.of("keywords", keywords()));
    }
}
