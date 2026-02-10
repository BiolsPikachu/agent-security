package com.agentsecurity.start.controller;

import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.model.ChatMessage;
import com.agentsecurity.common.model.ModelRequest;
import com.agentsecurity.model.service.ModelGatewayResult;
import com.agentsecurity.model.service.SecureModelGatewayService;
import com.agentsecurity.start.platform.TraceContextFactory;
import com.agentsecurity.start.security.ApiKeyAuthService;
import com.agentsecurity.start.security.AuthPrincipal;
import com.agentsecurity.start.security.GatewayConcurrencyLimiter;
import com.agentsecurity.start.dto.ChatCompletionRequestDto;
import com.agentsecurity.start.dto.ChatCompletionResponseDto;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/v1")
public class ModelGatewayController {

    private final ApiKeyAuthService apiKeyAuthService;
    private final GatewayConcurrencyLimiter concurrencyLimiter;
    private final TraceContextFactory traceContextFactory;
    private final SecureModelGatewayService modelGatewayService;

    public ModelGatewayController(ApiKeyAuthService apiKeyAuthService,
                                  GatewayConcurrencyLimiter concurrencyLimiter,
                                  TraceContextFactory traceContextFactory,
                                  SecureModelGatewayService modelGatewayService) {
        this.apiKeyAuthService = apiKeyAuthService;
        this.concurrencyLimiter = concurrencyLimiter;
        this.traceContextFactory = traceContextFactory;
        this.modelGatewayService = modelGatewayService;
    }

    @PostMapping("/internal/chat/completions")
    public ResponseEntity<ChatCompletionResponseDto> chatCompletion(@Valid @RequestBody ChatCompletionRequestDto request,
                                                                    HttpServletRequest servletRequest) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(servletRequest);

        ModelGatewayResult result = concurrencyLimiter.executeModelCall(() -> {
            TraceContext fallbackTraceContext = traceContextFactory.fromHeaders(servletRequest, request.userId());
            TraceContext traceContext = TraceContext.builder()
                    .traceId(request.traceId() == null ? fallbackTraceContext.traceId() : request.traceId())
                    .tenantId(apiKeyAuthService.resolveTenantId(principal, request.tenantId(), fallbackTraceContext.tenantId()))
                    .agentId(apiKeyAuthService.resolveAgentId(principal, request.agentId(), fallbackTraceContext.agentId()))
                    .sessionId(request.sessionId() == null ? fallbackTraceContext.sessionId() : request.sessionId())
                    .userId(request.userId() == null ? fallbackTraceContext.userId() : request.userId())
                    .build();

            List<ChatMessage> messages = request.messages().stream()
                    .map(message -> new ChatMessage(message.role(), message.content()))
                    .toList();

            ModelRequest modelRequest = new ModelRequest(
                    request.model(),
                    messages,
                    request.temperature() == null ? 0.2 : request.temperature(),
                    request.maxTokens() == null ? 1024 : request.maxTokens(),
                    request.metadata()
            );
            return modelGatewayService.process(modelRequest, traceContext);
        });

        List<Map<String, Object>> toolCalls = result.response().toolCalls().stream()
                .map(toolCall -> Map.of("name", toolCall.name(), "arguments", toolCall.arguments()))
                .toList();

        ChatCompletionResponseDto response = new ChatCompletionResponseDto(
                result.traceId(),
                result.policyDecision().action().name(),
                result.response().finishReason(),
                result.response().content(),
                toolCalls,
                result.policyDecision().reason()
        );

        return ResponseEntity.ok(response);
    }
}
