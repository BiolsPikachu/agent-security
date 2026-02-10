package com.agentsecurity.tool;

import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.policy.DecisionAction;
import com.agentsecurity.common.policy.RiskLevel;
import com.agentsecurity.common.tool.ToolDefinition;
import com.agentsecurity.common.tool.ToolInvocationRequest;
import com.agentsecurity.policy.chain.DefaultPolicyEngine;
import com.agentsecurity.policy.chain.PolicyRuleRegistry;
import com.agentsecurity.policy.rule.HighRiskToolConfirmRule;
import com.agentsecurity.storage.memory.InMemoryAuditEventStore;
import com.agentsecurity.storage.memory.InMemoryIdempotencyStore;
import com.agentsecurity.storage.memory.InMemoryToolDefinitionStore;
import com.agentsecurity.tool.client.MockToolProviderClient;
import com.agentsecurity.tool.registry.ToolRegistryService;
import com.agentsecurity.tool.service.SecureToolGatewayService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;

class SecureToolGatewayServiceTest {

    @Test
    void shouldRequireConfirmationForHighRiskTool() {
        PolicyRuleRegistry registry = new PolicyRuleRegistry();
        registry.register(new HighRiskToolConfirmRule());

        var toolStore = new InMemoryToolDefinitionStore();
        ToolRegistryService toolRegistryService = new ToolRegistryService(toolStore);
        toolRegistryService.register(new ToolDefinition(
                "db.query",
                "database query",
                RiskLevel.HIGH,
                Set.of("admin", "service"),
                Set.of("sql"),
                1500,
                4096
        ));

        SecureToolGatewayService service = new SecureToolGatewayService(
                new DefaultPolicyEngine(registry),
                new InMemoryAuditEventStore(),
                new InMemoryIdempotencyStore(),
                toolRegistryService,
                new MockToolProviderClient(),
                Executors.newVirtualThreadPerTaskExecutor()
        );

        ToolInvocationRequest request = new ToolInvocationRequest(
                TraceContext.builder().tenantId("t1").agentId("a1").build(),
                "service",
                "db.query",
                Map.of("sql", "select 1"),
                "idmp-1"
        );

        var result = service.invoke(request);
        Assertions.assertEquals(DecisionAction.ASK_USER, result.policyDecision().action());
        Assertions.assertFalse(result.response().success());
    }

    @Test
    void shouldAllowConfirmedHighRiskToolAndStripConfirmMarker() {
        PolicyRuleRegistry registry = new PolicyRuleRegistry();
        registry.register(new HighRiskToolConfirmRule(true, false));

        var toolStore = new InMemoryToolDefinitionStore();
        ToolRegistryService toolRegistryService = new ToolRegistryService(toolStore);
        toolRegistryService.register(new ToolDefinition(
                "custom.highrisk.echo",
                "high risk echo tool",
                RiskLevel.HIGH,
                Set.of("service", "admin"),
                Set.of("q"),
                1500,
                4096
        ));

        SecureToolGatewayService service = new SecureToolGatewayService(
                new DefaultPolicyEngine(registry),
                new InMemoryAuditEventStore(),
                new InMemoryIdempotencyStore(),
                toolRegistryService,
                new MockToolProviderClient(),
                Executors.newVirtualThreadPerTaskExecutor()
        );

        ToolInvocationRequest request = new ToolInvocationRequest(
                TraceContext.builder().tenantId("t1").agentId("a1").build(),
                "service",
                "custom.highrisk.echo",
                Map.of("q", "hello", "__confirm", true),
                "idmp-2"
        );

        var result = service.invoke(request);
        Assertions.assertEquals(DecisionAction.ALLOW, result.policyDecision().action());
        Assertions.assertTrue(result.response().success());

        @SuppressWarnings("unchecked")
        Map<String, Object> echoed = (Map<String, Object>) result.response().payload().get("echo");
        Assertions.assertNotNull(echoed);
        Assertions.assertFalse(echoed.containsKey("__confirm"));
        Assertions.assertEquals("hello", echoed.get("q"));
    }
}
