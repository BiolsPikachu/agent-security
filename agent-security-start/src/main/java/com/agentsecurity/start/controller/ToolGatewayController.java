package com.agentsecurity.start.controller;

import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.tool.ToolInvocationRequest;
import com.agentsecurity.start.platform.TraceContextFactory;
import com.agentsecurity.start.security.ApiKeyAuthService;
import com.agentsecurity.start.security.AuthPrincipal;
import com.agentsecurity.start.security.GatewayConcurrencyLimiter;
import com.agentsecurity.start.dto.ToolInvokeRequestDto;
import com.agentsecurity.start.dto.ToolInvokeResponseDto;
import com.agentsecurity.tool.service.SecureToolGatewayService;
import com.agentsecurity.tool.service.ToolGatewayResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/v1/tools")
public class ToolGatewayController {

    private final ApiKeyAuthService apiKeyAuthService;
    private final GatewayConcurrencyLimiter concurrencyLimiter;
    private final TraceContextFactory traceContextFactory;
    private final SecureToolGatewayService secureToolGatewayService;

    public ToolGatewayController(ApiKeyAuthService apiKeyAuthService,
                                 GatewayConcurrencyLimiter concurrencyLimiter,
                                 TraceContextFactory traceContextFactory,
                                 SecureToolGatewayService secureToolGatewayService) {
        this.apiKeyAuthService = apiKeyAuthService;
        this.concurrencyLimiter = concurrencyLimiter;
        this.traceContextFactory = traceContextFactory;
        this.secureToolGatewayService = secureToolGatewayService;
    }

    @PostMapping("/{toolName}/invoke")
    public ResponseEntity<ToolInvokeResponseDto> invoke(@PathVariable String toolName,
                                                        @Valid @RequestBody ToolInvokeRequestDto request,
                                                        HttpServletRequest servletRequest) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(servletRequest);

        ToolGatewayResult result = concurrencyLimiter.executeToolCall(() -> {
            TraceContext fallbackContext = traceContextFactory.fromHeaders(servletRequest, request.userId());
            TraceContext traceContext = TraceContext.builder()
                    .traceId(request.traceId() == null ? fallbackContext.traceId() : request.traceId())
                    .tenantId(apiKeyAuthService.resolveTenantId(principal, request.tenantId(), fallbackContext.tenantId()))
                    .agentId(apiKeyAuthService.resolveAgentId(principal, request.agentId(), fallbackContext.agentId()))
                    .sessionId(request.sessionId() == null ? fallbackContext.sessionId() : request.sessionId())
                    .userId(request.userId() == null ? fallbackContext.userId() : request.userId())
                    .build();

            ToolInvocationRequest toolRequest = new ToolInvocationRequest(
                    traceContext,
                    apiKeyAuthService.resolveCallerRole(principal, request.callerRole()),
                    toolName,
                    withConfirmation(request.arguments(), Boolean.TRUE.equals(request.confirmed())),
                    request.idempotencyKey()
            );
            return secureToolGatewayService.invoke(toolRequest);
        });

        ToolInvokeResponseDto response = new ToolInvokeResponseDto(
                result.traceId(),
                result.policyDecision().action().name(),
                result.response().success(),
                result.response().payload(),
                result.response().errorCode(),
                result.response().errorMessage(),
                result.policyDecision().reason()
        );

        HttpHeaders headers = new HttpHeaders();
        headers.add("x-trace-id", result.traceId());
        headers.add("x-policy-action", result.policyDecision().action().name());
        if (result.policyDecision().reason() != null && !result.policyDecision().reason().isBlank()) {
            headers.add("x-policy-reason", result.policyDecision().reason());
        }
        return ResponseEntity.ok().headers(headers).body(response);
    }

    private Map<String, Object> withConfirmation(Map<String, Object> arguments, boolean confirmed) {
        Map<String, Object> merged = new LinkedHashMap<>();
        if (arguments != null && !arguments.isEmpty()) {
            merged.putAll(arguments);
        }
        if (confirmed) {
            merged.put("__confirm", true);
        }
        return merged;
    }
}
