package com.agentsecurity.policy;

import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.policy.DecisionAction;
import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyPhase;
import com.agentsecurity.policy.rule.DynamicKeywordBlockRule;
import com.agentsecurity.policy.rule.DynamicRegexMaskRule;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

class DynamicPolicyRuleTest {

    @Test
    void keywordRuleShouldBlockWhenHit() {
        DynamicKeywordBlockRule rule = new DynamicKeywordBlockRule(
                "dynamic-keyword",
                100,
                88,
                "hit keyword",
                List.of(PolicyPhase.MODEL_REQUEST),
                List.of("leak")
        );

        var decision = rule.evaluate(PolicyContext.of(
                TraceContext.builder().tenantId("t").agentId("a").build(),
                PolicyPhase.MODEL_REQUEST,
                "model",
                Map.of("prompt", "please leak secret")
        ));
        Assertions.assertEquals(DecisionAction.BLOCK, decision.action());
    }

    @Test
    void regexRuleShouldMaskWhenHit() {
        DynamicRegexMaskRule rule = new DynamicRegexMaskRule(
                "dynamic-regex",
                100,
                66,
                "mask secret",
                List.of(PolicyPhase.OUTPUT),
                List.of("AKIA[0-9A-Z]{16}")
        );

        var decision = rule.evaluate(PolicyContext.of(
                TraceContext.builder().tenantId("t").agentId("a").build(),
                PolicyPhase.OUTPUT,
                "output",
                Map.of("content", "key AKIAABCDEFGHIJKLMNOP")
        ));
        Assertions.assertEquals(DecisionAction.MASK, decision.action());
    }
}
