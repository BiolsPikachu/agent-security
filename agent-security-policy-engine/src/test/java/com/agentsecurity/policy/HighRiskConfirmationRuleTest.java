package com.agentsecurity.policy;

import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.policy.DecisionAction;
import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyPhase;
import com.agentsecurity.common.policy.RiskLevel;
import com.agentsecurity.policy.rule.A2AIntentConfirmRule;
import com.agentsecurity.policy.rule.HighRiskSkillConfirmRule;
import com.agentsecurity.policy.rule.HighRiskToolConfirmRule;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.Map;

class HighRiskConfirmationRuleTest {

    @Test
    void toolRuleShouldAskUserWithoutConfirmation() {
        HighRiskToolConfirmRule rule = new HighRiskToolConfirmRule(false, false);
        PolicyContext context = PolicyContext.of(
                TraceContext.builder().tenantId("t1").agentId("a1").build(),
                PolicyPhase.TOOL_REQUEST,
                "tool",
                Map.of(
                        "toolName", "db.query",
                        "toolRiskLevel", RiskLevel.HIGH.name(),
                        "callerRole", "service",
                        "arguments", Map.of("sql", "select 1")
                )
        );

        Assertions.assertEquals(DecisionAction.ASK_USER, rule.evaluate(context).action());
    }

    @Test
    void toolRuleShouldAllowWhenConfirmed() {
        HighRiskToolConfirmRule rule = new HighRiskToolConfirmRule(true, false);
        PolicyContext context = PolicyContext.of(
                TraceContext.builder().tenantId("t1").agentId("a1").build(),
                PolicyPhase.TOOL_REQUEST,
                "tool",
                Map.of(
                        "toolName", "db.query",
                        "toolRiskLevel", RiskLevel.CRITICAL.name(),
                        "callerRole", "service",
                        "arguments", Map.of("__confirm", true, "sql", "select 1")
                )
        );

        Assertions.assertEquals(DecisionAction.ALLOW, rule.evaluate(context).action());
    }

    @Test
    void skillRuleShouldAllowWhenConfirmed() {
        HighRiskSkillConfirmRule rule = new HighRiskSkillConfirmRule(false, false);
        PolicyContext context = PolicyContext.of(
                TraceContext.builder().tenantId("t1").agentId("a1").build(),
                PolicyPhase.PRE_SKILL,
                "skill",
                Map.of(
                        "skillId", "db.readonly.report",
                        "skillRiskLevel", RiskLevel.HIGH.name(),
                        "callerRole", "service",
                        "confirmRequired", true,
                        "input", Map.of("__confirm", "true")
                )
        );

        Assertions.assertEquals(DecisionAction.ALLOW, rule.evaluate(context).action());
    }

    @Test
    void a2aRuleShouldAllowWhenConfirmed() {
        A2AIntentConfirmRule rule = new A2AIntentConfirmRule(false, false);
        PolicyContext context = PolicyContext.of(
                TraceContext.builder().tenantId("t1").agentId("a1").build(),
                PolicyPhase.PRE_A2A,
                "a2a",
                Map.of(
                        "intent", "execute_tool",
                        "callerRole", "service",
                        "securityContext", Map.of("confirmed", "true")
                )
        );

        Assertions.assertEquals(DecisionAction.ALLOW, rule.evaluate(context).action());
    }
}
