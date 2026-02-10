package com.agentsecurity.start.controller;

import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.model.ChatMessage;
import com.agentsecurity.common.model.ModelRequest;
import com.agentsecurity.common.tool.ToolInvocationRequest;
import com.agentsecurity.model.service.ModelGatewayResult;
import com.agentsecurity.model.service.SecureModelGatewayService;
import com.agentsecurity.start.dto.ChainRunRequestDto;
import com.agentsecurity.start.dto.ChainRunResponseDto;
import com.agentsecurity.start.platform.TraceContextFactory;
import com.agentsecurity.start.security.ApiKeyAuthService;
import com.agentsecurity.start.security.AuthPrincipal;
import com.agentsecurity.start.security.GatewayConcurrencyLimiter;
import com.agentsecurity.tool.service.SecureToolGatewayService;
import com.agentsecurity.tool.service.ToolGatewayResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/v1/chain")
public class ChainRunnerController {

    private final ApiKeyAuthService apiKeyAuthService;
    private final GatewayConcurrencyLimiter concurrencyLimiter;
    private final TraceContextFactory traceContextFactory;
    private final SecureModelGatewayService secureModelGatewayService;
    private final SecureToolGatewayService secureToolGatewayService;

    public ChainRunnerController(ApiKeyAuthService apiKeyAuthService,
                                 GatewayConcurrencyLimiter concurrencyLimiter,
                                 TraceContextFactory traceContextFactory,
                                 SecureModelGatewayService secureModelGatewayService,
                                 SecureToolGatewayService secureToolGatewayService) {
        this.apiKeyAuthService = apiKeyAuthService;
        this.concurrencyLimiter = concurrencyLimiter;
        this.traceContextFactory = traceContextFactory;
        this.secureModelGatewayService = secureModelGatewayService;
        this.secureToolGatewayService = secureToolGatewayService;
    }

    @PostMapping("/run")
    public ResponseEntity<ChainRunResponseDto> run(@Valid @RequestBody ChainRunRequestDto request,
                                                    HttpServletRequest servletRequest) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(servletRequest);

        TraceContext fallback = traceContextFactory.fromHeaders(servletRequest, request.userId());
        TraceContext traceContext = TraceContext.builder()
                .traceId(request.traceId() == null ? fallback.traceId() : request.traceId())
                .tenantId(apiKeyAuthService.resolveTenantId(principal, request.tenantId(), fallback.tenantId()))
                .agentId(apiKeyAuthService.resolveAgentId(principal, request.agentId(), fallback.agentId()))
                .sessionId(request.sessionId() == null ? fallback.sessionId() : request.sessionId())
                .userId(request.userId() == null ? fallback.userId() : request.userId())
                .build();

        ModelRequest modelRequest = new ModelRequest(
                request.model(),
                List.of(new ChatMessage("user", request.input())),
                0.2,
                512,
                Map.of("platform", "chain-runner")
        );

        ModelGatewayResult modelResult = concurrencyLimiter.executeModelCall(() -> secureModelGatewayService.process(modelRequest, traceContext));
        List<Map<String, Object>> toolCalls = modelResult.response().toolCalls().stream()
                .map(call -> Map.of("name", call.name(), "arguments", call.arguments()))
                .toList();

        List<Map<String, Object>> toolResults = new ArrayList<>();
        for (var call : modelResult.response().toolCalls()) {
            ToolInvocationRequest toolRequest = new ToolInvocationRequest(
                    traceContext,
                    apiKeyAuthService.resolveCallerRole(principal, request.callerRole()),
                    call.name(),
                    call.arguments(),
                    null
            );
            ToolGatewayResult toolResult = concurrencyLimiter.executeToolCall(() -> secureToolGatewayService.invoke(toolRequest));
            toolResults.add(Map.of(
                    "tool", call.name(),
                    "success", toolResult.response().success(),
                    "action", toolResult.policyDecision().action().name(),
                    "payload", toolResult.response().payload(),
                    "errorCode", toolResult.response().errorCode(),
                    "errorMessage", toolResult.response().errorMessage()
            ));
        }

        ChainRunResponseDto response = new ChainRunResponseDto(
                traceContext.traceId(),
                modelResult.policyDecision().action().name(),
                modelResult.response().content(),
                toolCalls,
                toolResults
        );
        return ResponseEntity.ok(response);
    }
}
