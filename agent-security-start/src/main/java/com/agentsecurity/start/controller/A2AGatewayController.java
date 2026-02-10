package com.agentsecurity.start.controller;

import com.agentsecurity.common.a2a.A2AAttachmentRef;
import com.agentsecurity.common.a2a.A2AMessageEnvelope;
import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.start.dto.a2a.A2AMessageRequestDto;
import com.agentsecurity.start.dto.a2a.A2AMessageResponseDto;
import com.agentsecurity.start.dto.a2a.A2ASignRequestDto;
import com.agentsecurity.start.exception.UnauthorizedException;
import com.agentsecurity.start.platform.TraceContextFactory;
import com.agentsecurity.start.security.ApiKeyAuthService;
import com.agentsecurity.start.security.AuthPrincipal;
import com.agentsecurity.start.security.GatewayConcurrencyLimiter;
import com.agentsecurity.start.service.A2AGatewayResult;
import com.agentsecurity.start.service.A2AGatewayService;
import com.agentsecurity.start.service.A2ASignatureService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/v1/a2a")
public class A2AGatewayController {

    private final ApiKeyAuthService apiKeyAuthService;
    private final GatewayConcurrencyLimiter concurrencyLimiter;
    private final TraceContextFactory traceContextFactory;
    private final A2ASignatureService a2aSignatureService;
    private final A2AGatewayService a2aGatewayService;

    public A2AGatewayController(ApiKeyAuthService apiKeyAuthService,
                                GatewayConcurrencyLimiter concurrencyLimiter,
                                TraceContextFactory traceContextFactory,
                                A2ASignatureService a2aSignatureService,
                                A2AGatewayService a2aGatewayService) {
        this.apiKeyAuthService = apiKeyAuthService;
        this.concurrencyLimiter = concurrencyLimiter;
        this.traceContextFactory = traceContextFactory;
        this.a2aSignatureService = a2aSignatureService;
        this.a2aGatewayService = a2aGatewayService;
    }

    @PostMapping("/sign")
    public ResponseEntity<Map<String, Object>> sign(@Valid @RequestBody A2ASignRequestDto request,
                                                     HttpServletRequest servletRequest) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(servletRequest);
        ensureAgentScope(principal, request.fromAgentId(), request.toAgentId());

        TraceContext traceContext = traceContextFactory.fromHeaders(servletRequest, null);
        Instant sentAt = request.sentAtEpochMillis() == null ? Instant.now() : Instant.ofEpochMilli(request.sentAtEpochMillis());

        A2AMessageEnvelope unsigned = new A2AMessageEnvelope(
                null,
                traceContext.traceId(),
                null,
                request.fromAgentId(),
                request.toAgentId(),
                request.intent(),
                request.payload(),
                List.of(),
                buildSecurityContext(traceContext),
                request.nonce(),
                sentAt,
                300_000L,
                ""
        );
        String signature = a2aSignatureService.sign(unsigned);

        return ResponseEntity.ok(Map.of(
                "traceId", unsigned.traceId(),
                "runId", unsigned.runId(),
                "messageId", unsigned.messageId(),
                "nonce", unsigned.nonce(),
                "sentAt", unsigned.sentAt().toString(),
                "sentAtEpochMillis", unsigned.sentAt().toEpochMilli(),
                "ttlMillis", unsigned.ttlMillis(),
                "signature", signature
        ));
    }

    @PostMapping("/messages")
    public ResponseEntity<A2AMessageResponseDto> relay(@Valid @RequestBody A2AMessageRequestDto request,
                                                        HttpServletRequest servletRequest) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(servletRequest);
        ensureAgentScope(principal, request.fromAgentId(), request.toAgentId());

        A2AGatewayResult result = concurrencyLimiter.executeToolCall(() -> {
            TraceContext fallback = traceContextFactory.fromHeaders(servletRequest, null);
            A2AMessageEnvelope envelope = toEnvelope(request, fallback);
            return a2aGatewayService.relay(envelope);
        });

        HttpHeaders headers = new HttpHeaders();
        headers.add("x-trace-id", result.traceId());
        headers.add("x-policy-action", result.decision().action().name());
        if (result.decision().reason() != null && !result.decision().reason().isBlank()) {
            headers.add("x-policy-reason", result.decision().reason());
        }

        A2AMessageResponseDto response = new A2AMessageResponseDto(
                result.traceId(),
                result.runId(),
                result.messageId(),
                result.decision().action().name(),
                result.decision().riskScore(),
                result.decision().reason(),
                result.accepted(),
                result.published(),
                result.output()
        );
        return ResponseEntity.ok().headers(headers).body(response);
    }

    private A2AMessageEnvelope toEnvelope(A2AMessageRequestDto request, TraceContext fallback) {
        List<A2AAttachmentRef> attachments = request.attachments() == null
                ? List.of()
                : request.attachments().stream()
                .map(item -> new A2AAttachmentRef(
                        item.sourceType(),
                        item.sourceId(),
                        item.version(),
                        item.checksum(),
                        item.metadata() == null ? Collections.emptyMap() : item.metadata()
                ))
                .toList();

        Map<String, String> securityContext = new LinkedHashMap<>(buildSecurityContext(fallback));
        if (request.securityContext() != null) {
            for (Map.Entry<String, String> entry : request.securityContext().entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    continue;
                }
                String normalizedKey = entry.getKey().trim().toLowerCase(Locale.ROOT);
                if (normalizedKey.equals("tenantid")
                        || normalizedKey.equals("tenant_id")
                        || normalizedKey.equals("agentid")
                        || normalizedKey.equals("agent_id")
                        || normalizedKey.equals("sessionid")
                        || normalizedKey.equals("session_id")
                        || normalizedKey.equals("userid")
                        || normalizedKey.equals("user_id")) {
                    continue;
                }
                securityContext.put(entry.getKey(), entry.getValue());
            }
        }

        return new A2AMessageEnvelope(
                request.messageId(),
                request.traceId() == null ? fallback.traceId() : request.traceId(),
                request.runId(),
                request.fromAgentId(),
                request.toAgentId(),
                request.intent(),
                request.payload(),
                attachments,
                securityContext,
                request.nonce(),
                request.sentAt(),
                request.ttlMillis() == null ? 300_000L : request.ttlMillis(),
                request.signature()
        );
    }

    private Map<String, String> buildSecurityContext(TraceContext traceContext) {
        Map<String, String> context = new LinkedHashMap<>();
        context.put("tenantId", traceContext.tenantId());
        context.put("agentId", traceContext.agentId());
        context.put("sessionId", traceContext.sessionId());
        context.put("userId", traceContext.userId());
        context.putAll(traceContext.tags());
        return context;
    }

    private void ensureAgentScope(AuthPrincipal principal, String fromAgentId, String toAgentId) {
        if (principal == null || principal.allowedAgents().isEmpty()) {
            return;
        }
        String from = normalize(fromAgentId);
        String to = normalize(toAgentId);
        if (!from.isBlank() && !principal.allowedAgents().contains(from)) {
            throw new UnauthorizedException("abac denied: fromAgentId out of scope");
        }
        if (!to.isBlank() && !principal.allowedAgents().contains(to)) {
            throw new UnauthorizedException("abac denied: toAgentId out of scope");
        }
    }

    private String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
