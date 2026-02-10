package com.agentsecurity.start.controller;

import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.skill.SkillInvocationRequest;
import com.agentsecurity.start.platform.TraceContextFactory;
import com.agentsecurity.start.security.ApiKeyAuthService;
import com.agentsecurity.start.security.AuthPrincipal;
import com.agentsecurity.start.security.GatewayConcurrencyLimiter;
import com.agentsecurity.start.service.SkillExecutionService;
import com.agentsecurity.start.service.SkillGatewayResult;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
public class DifySkillController {

    private final ApiKeyAuthService apiKeyAuthService;
    private final GatewayConcurrencyLimiter concurrencyLimiter;
    private final TraceContextFactory traceContextFactory;
    private final SkillExecutionService skillExecutionService;

    public DifySkillController(ApiKeyAuthService apiKeyAuthService,
                               GatewayConcurrencyLimiter concurrencyLimiter,
                               TraceContextFactory traceContextFactory,
                               SkillExecutionService skillExecutionService) {
        this.apiKeyAuthService = apiKeyAuthService;
        this.concurrencyLimiter = concurrencyLimiter;
        this.traceContextFactory = traceContextFactory;
        this.skillExecutionService = skillExecutionService;
    }

    @PostMapping({"/platform/dify/skills/{skillId}/invoke", "/integration/dify/skills/{skillId}/invoke"})
    public ResponseEntity<Map<String, Object>> invokeForDify(@PathVariable String skillId,
                                                              @RequestBody Map<String, Object> payload,
                                                              HttpServletRequest servletRequest) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(servletRequest);

        SkillGatewayResult result = concurrencyLimiter.executeToolCall(() -> {
            String requestUser = asString(payload.get("user_id"));
            TraceContext fallback = traceContextFactory.fromHeaders(servletRequest, requestUser);
            TraceContext traceContext = TraceContext.builder()
                    .traceId(asString(payload.get("trace_id")) == null ? fallback.traceId() : asString(payload.get("trace_id")))
                    .tenantId(apiKeyAuthService.resolveTenantId(principal, asString(payload.get("tenant_id")), fallback.tenantId()))
                    .agentId(apiKeyAuthService.resolveAgentId(principal, asString(payload.get("agent_id")), fallback.agentId()))
                    .sessionId(asString(payload.get("session_id")) == null ? fallback.sessionId() : asString(payload.get("session_id")))
                    .userId(requestUser == null ? fallback.userId() : requestUser)
                    .build();

            @SuppressWarnings("unchecked")
            Map<String, Object> explicitInput = payload.get("input") instanceof Map<?, ?> map
                    ? (Map<String, Object>) map
                    : null;

            Map<String, Object> input = explicitInput == null ? extractInput(payload) : explicitInput;
            input = withConfirmation(input, payload);
            SkillInvocationRequest invocationRequest = new SkillInvocationRequest(
                    traceContext,
                    asString(payload.get("caller_agent_id")) == null ? traceContext.agentId() : asString(payload.get("caller_agent_id")),
                    apiKeyAuthService.resolveCallerRole(principal, asString(payload.get("caller_role"))),
                    skillId,
                    input,
                    asString(payload.get("idempotency_key"))
            );
            return skillExecutionService.execute(invocationRequest);
        });

        HttpHeaders headers = new HttpHeaders();
        headers.add("x-trace-id", result.traceId());
        headers.add("x-policy-action", result.decision().action().name());
        if (result.decision().reason() != null && !result.decision().reason().isBlank()) {
            headers.add("x-policy-reason", result.decision().reason());
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ok", result.response().success());
        body.put("trace_id", result.traceId());
        body.put("skill_id", result.skillId());
        body.put("action", result.decision().action().name());
        body.put("risk_score", result.decision().riskScore());
        body.put("policy_reason", result.decision().reason());
        body.put("data", result.response().output());
        body.put("error_code", result.response().errorCode());
        body.put("error_message", result.response().errorMessage());

        return ResponseEntity.ok().headers(headers).body(body);
    }

    private Map<String, Object> extractInput(Map<String, Object> payload) {
        Map<String, Object> input = new LinkedHashMap<>();
        for (var entry : payload.entrySet()) {
            String key = entry.getKey();
            if (key == null) {
                continue;
            }
            if (key.equals("trace_id") || key.equals("tenant_id") || key.equals("agent_id")
                    || key.equals("session_id") || key.equals("user_id") || key.equals("caller_role")
                    || key.equals("caller_agent_id") || key.equals("idempotency_key") || key.equals("input")
                    || key.equals("confirm") || key.equals("confirmed")) {
                continue;
            }
            input.put(key, entry.getValue());
        }
        return input;
    }

    private Map<String, Object> withConfirmation(Map<String, Object> input,
                                                 Map<String, Object> payload) {
        Map<String, Object> merged = new LinkedHashMap<>();
        if (input != null && !input.isEmpty()) {
            merged.putAll(input);
        }
        if (asBoolean(payload.get("confirmed")) || asBoolean(payload.get("confirm"))) {
            merged.put("__confirm", true);
        }
        return merged;
    }

    private String asString(Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString();
        return text.isBlank() ? null : text;
    }

    private boolean asBoolean(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        String text = value.toString().trim().toLowerCase();
        return "true".equals(text)
                || "1".equals(text)
                || "yes".equals(text)
                || "y".equals(text)
                || "approved".equals(text)
                || "confirm".equals(text);
    }
}
