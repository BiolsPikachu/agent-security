package com.agentsecurity.policy;

import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.policy.DecisionAction;
import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyPhase;
import com.agentsecurity.policy.rule.AgentBehaviorBoundaryRule;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

class AgentBehaviorBoundaryRuleTest {

    @Test
    void shouldBlockDeniedToolForScopedAgent() {
        AgentBehaviorBoundaryRule.BehaviorRuleConfig config = new AgentBehaviorBoundaryRule.BehaviorRuleConfig(
                "finance-tool-block",
                true,
                Set.of(PolicyPhase.TOOL_REQUEST),
                Set.of("default-tenant"),
                Set.of("finance-agent"),
                Set.of("service"),
                Set.of(),
                Set.of("db.query"),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                DecisionAction.BLOCK,
                96,
                "finance agent cannot execute db.query directly"
        );

        AgentBehaviorBoundaryRule rule = new AgentBehaviorBoundaryRule(true, List.of(config));
        PolicyContext context = PolicyContext.of(
                TraceContext.builder()
                        .tenantId("default-tenant")
                        .agentId("finance-agent")
                        .build(),
                PolicyPhase.TOOL_REQUEST,
                "tool-request",
                Map.of(
                        "toolName", "db.query",
                        "callerRole", "service"
                )
        );

        var decision = rule.evaluate(context);
        Assertions.assertEquals(DecisionAction.BLOCK, decision.action());
        Assertions.assertEquals("finance-tool-block", decision.details().get("ruleName"));
        Assertions.assertEquals("toolName", decision.details().get("matchedField"));
    }

    @Test
    void shouldAskUserWhenPayloadKeywordMatched() {
        AgentBehaviorBoundaryRule.BehaviorRuleConfig config = new AgentBehaviorBoundaryRule.BehaviorRuleConfig(
                "network-egress-confirm",
                true,
                Set.of(PolicyPhase.PRE_A2A),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of("http://", "https://"),
                DecisionAction.ASK_USER,
                84,
                "external request requires user confirmation"
        );

        AgentBehaviorBoundaryRule rule = new AgentBehaviorBoundaryRule(true, List.of(config));
        PolicyContext context = PolicyContext.of(
                TraceContext.builder()
                        .tenantId("default-tenant")
                        .agentId("ops-agent")
                        .build(),
                PolicyPhase.PRE_A2A,
                "a2a-pre",
                Map.of(
                        "intent", "relay_text",
                        "payload", Map.of("text", "call https://example.com/notify")
                )
        );

        var decision = rule.evaluate(context);
        Assertions.assertEquals(DecisionAction.ASK_USER, decision.action());
        Assertions.assertEquals("payloadKeyword", decision.details().get("matchedField"));
    }

    @Test
    void shouldAllowWhenScopeDoesNotMatch() {
        AgentBehaviorBoundaryRule.BehaviorRuleConfig config = new AgentBehaviorBoundaryRule.BehaviorRuleConfig(
                "tenant-a-only",
                true,
                Set.of(PolicyPhase.MODEL_REQUEST),
                Set.of("tenant-a"),
                Set.of(),
                Set.of(),
                Set.of("gpt-4o"),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                DecisionAction.BLOCK,
                90,
                "restricted model"
        );

        AgentBehaviorBoundaryRule rule = new AgentBehaviorBoundaryRule(true, List.of(config));
        PolicyContext context = PolicyContext.of(
                TraceContext.builder()
                        .tenantId("tenant-b")
                        .agentId("agent-1")
                        .build(),
                PolicyPhase.MODEL_REQUEST,
                "model-request",
                Map.of("model", "gpt-4o")
        );

        var decision = rule.evaluate(context);
        Assertions.assertEquals(DecisionAction.ALLOW, decision.action());
    }
}
