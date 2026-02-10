package com.agentsecurity.start.controller;

import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.tool.ToolInvocationRequest;
import com.agentsecurity.start.platform.TraceContextFactory;
import com.agentsecurity.start.security.ApiKeyAuthService;
import com.agentsecurity.start.security.AuthPrincipal;
import com.agentsecurity.start.security.GatewayConcurrencyLimiter;
import com.agentsecurity.tool.service.SecureToolGatewayService;
import com.agentsecurity.tool.service.ToolGatewayResult;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@RestController
public class DifyToolController {

    private static final Set<String> RESERVED_KEYS = Set.of(
            "trace_id", "tenant_id", "agent_id", "session_id", "user_id", "caller_role",
            "idempotency_key", "arguments", "confirm", "confirmed"
    );

    private final ApiKeyAuthService apiKeyAuthService;
    private final GatewayConcurrencyLimiter concurrencyLimiter;
    private final TraceContextFactory traceContextFactory;
    private final SecureToolGatewayService secureToolGatewayService;

    public DifyToolController(ApiKeyAuthService apiKeyAuthService,
                              GatewayConcurrencyLimiter concurrencyLimiter,
                              TraceContextFactory traceContextFactory,
                              SecureToolGatewayService secureToolGatewayService) {
        this.apiKeyAuthService = apiKeyAuthService;
        this.concurrencyLimiter = concurrencyLimiter;
        this.traceContextFactory = traceContextFactory;
        this.secureToolGatewayService = secureToolGatewayService;
    }

    @PostMapping({"/platform/dify/tools/weather_lookup", "/integration/dify/tools/weather_lookup"})
    public ResponseEntity<Map<String, Object>> invokeWeatherTool(@RequestBody Map<String, Object> payload,
                                                                  HttpServletRequest request) {
        return invokeInternal("weather_lookup", payload, request);
    }

    @PostMapping({"/platform/dify/tools/db_query", "/integration/dify/tools/db_query"})
    public ResponseEntity<Map<String, Object>> invokeDbTool(@RequestBody Map<String, Object> payload,
                                                             HttpServletRequest request) {
        return invokeInternal("db_query", payload, request);
    }

    @PostMapping({"/platform/dify/tools/{toolName}", "/integration/dify/tools/{toolName}"})
    public ResponseEntity<Map<String, Object>> invokeDifyTool(@PathVariable String toolName,
                                                               @RequestBody Map<String, Object> payload,
                                                               HttpServletRequest request) {
        return invokeInternal(toolName, payload, request);
    }

    private ResponseEntity<Map<String, Object>> invokeInternal(String toolName,
                                                               Map<String, Object> payload,
                                                               HttpServletRequest request) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(request);

        ToolGatewayResult result = concurrencyLimiter.executeToolCall(() -> {
            TraceContext context = traceContextFactory.fromHeaders(request, asString(payload.get("user_id")));
            TraceContext traceContext = TraceContext.builder()
                    .traceId(asString(payload.get("trace_id")) == null ? context.traceId() : asString(payload.get("trace_id")))
                    .tenantId(apiKeyAuthService.resolveTenantId(principal, asString(payload.get("tenant_id")), context.tenantId()))
                    .agentId(apiKeyAuthService.resolveAgentId(principal, asString(payload.get("agent_id")), context.agentId()))
                    .sessionId(asString(payload.get("session_id")) == null ? context.sessionId() : asString(payload.get("session_id")))
                    .userId(asString(payload.get("user_id")) == null ? context.userId() : asString(payload.get("user_id")))
                    .build();

            @SuppressWarnings("unchecked")
            Map<String, Object> explicitArguments = payload.get("arguments") instanceof Map<?, ?> map
                    ? (Map<String, Object>) map
                    : null;

            Map<String, Object> arguments = explicitArguments == null
                    ? extractArguments(payload)
                    : explicitArguments;
            arguments = withConfirmation(arguments, payload);

            String normalizedToolName = normalizeToolName(toolName);
            String callerRole = apiKeyAuthService.resolveCallerRole(principal, asString(payload.get("caller_role")));
            String idempotencyKey = asString(payload.get("idempotency_key"));

            ToolInvocationRequest toolRequest = new ToolInvocationRequest(
                    traceContext,
                    callerRole,
                    normalizedToolName,
                    arguments,
                    idempotencyKey
            );
            return secureToolGatewayService.invoke(toolRequest);
        });

        HttpHeaders headers = new HttpHeaders();
        headers.add("x-trace-id", result.traceId());
        headers.add("x-policy-action", result.policyDecision().action().name());
        if (result.policyDecision().reason() != null && !result.policyDecision().reason().isBlank()) {
            headers.add("x-policy-reason", result.policyDecision().reason());
        }
        return ResponseEntity.ok().headers(headers).body(Map.of(
                "ok", result.response().success(),
                "trace_id", result.traceId(),
                "action", result.policyDecision().action().name(),
                "policy_reason", result.policyDecision().reason(),
                "data", result.response().payload(),
                "error_code", result.response().errorCode(),
                "error_message", result.response().errorMessage()
        ));
    }

    private Map<String, Object> extractArguments(Map<String, Object> payload) {
        Map<String, Object> arguments = new LinkedHashMap<>();
        for (var entry : payload.entrySet()) {
            if (!RESERVED_KEYS.contains(entry.getKey())) {
                arguments.put(entry.getKey(), entry.getValue());
            }
        }
        return arguments;
    }

    private Map<String, Object> withConfirmation(Map<String, Object> arguments,
                                                 Map<String, Object> payload) {
        Map<String, Object> merged = new LinkedHashMap<>();
        if (arguments != null && !arguments.isEmpty()) {
            merged.putAll(arguments);
        }
        if (asBoolean(payload.get("confirmed")) || asBoolean(payload.get("confirm"))) {
            merged.put("__confirm", true);
        }
        return merged;
    }

    private String normalizeToolName(String toolName) {
        if (toolName == null) {
            return "";
        }
        String normalized = toolName.trim();
        if (normalized.contains("_")) {
            normalized = normalized.replace('_', '.');
        }
        if (normalized.contains("-")) {
            normalized = normalized.replace('-', '.');
        }
        return normalized;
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
