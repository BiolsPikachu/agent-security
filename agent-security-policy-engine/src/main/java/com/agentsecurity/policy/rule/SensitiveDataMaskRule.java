package com.agentsecurity.policy.rule;

import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyDecision;
import com.agentsecurity.common.policy.PolicyPhase;

import java.util.Map;
import java.util.regex.Pattern;

public class SensitiveDataMaskRule implements PolicyRule {

    private static final Pattern OPENAI_KEY = Pattern.compile("sk-[a-zA-Z0-9]{20,}");
    private static final Pattern AWS_KEY = Pattern.compile("AKIA[0-9A-Z]{16}");

    @Override
    public String name() {
        return "sensitive-data-mask-rule";
    }

    @Override
    public int priority() {
        return 20;
    }

    @Override
    public boolean supports(PolicyContext context) {
        return context.phase() == PolicyPhase.PRE_A2A
                || context.phase() == PolicyPhase.POST_A2A
                || context.phase() == PolicyPhase.MODEL_REQUEST
                || context.phase() == PolicyPhase.MODEL_RESPONSE
                || context.phase() == PolicyPhase.PRE_SKILL
                || context.phase() == PolicyPhase.POST_SKILL
                || context.phase() == PolicyPhase.TOOL_RESPONSE
                || context.phase() == PolicyPhase.KB_INGEST
                || context.phase() == PolicyPhase.KB_RETRIEVE
                || context.phase() == PolicyPhase.MCP_RUNTIME_SCAN
                || context.phase() == PolicyPhase.OUTPUT;
    }

    @Override
    public PolicyDecision evaluate(PolicyContext context) {
        String payload = context.payload().toString();
        if (OPENAI_KEY.matcher(payload).find() || AWS_KEY.matcher(payload).find()) {
            return PolicyDecision.mask(70, "sensitive credential pattern detected", Map.of("phase", context.phase().name()));
        }
        return PolicyDecision.allow();
    }
}
