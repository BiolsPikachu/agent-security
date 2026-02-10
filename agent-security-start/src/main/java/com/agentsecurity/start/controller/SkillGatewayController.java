package com.agentsecurity.start.controller;

import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.policy.RiskLevel;
import com.agentsecurity.common.skill.SkillDefinition;
import com.agentsecurity.common.skill.SkillInvocationRequest;
import com.agentsecurity.start.dto.skill.SkillDefinitionUpsertRequest;
import com.agentsecurity.start.dto.skill.SkillInvokeRequest;
import com.agentsecurity.start.dto.skill.SkillInvokeResponse;
import com.agentsecurity.start.platform.TraceContextFactory;
import com.agentsecurity.start.security.ApiKeyAuthService;
import com.agentsecurity.start.security.AuthPrincipal;
import com.agentsecurity.start.security.GatewayConcurrencyLimiter;
import com.agentsecurity.start.service.SkillExecutionService;
import com.agentsecurity.start.service.SkillGatewayResult;
import com.agentsecurity.start.service.SkillRegistryService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/v1/skills")
public class SkillGatewayController {

    private final ApiKeyAuthService apiKeyAuthService;
    private final GatewayConcurrencyLimiter concurrencyLimiter;
    private final TraceContextFactory traceContextFactory;
    private final SkillRegistryService skillRegistryService;
    private final SkillExecutionService skillExecutionService;

    public SkillGatewayController(ApiKeyAuthService apiKeyAuthService,
                                  GatewayConcurrencyLimiter concurrencyLimiter,
                                  TraceContextFactory traceContextFactory,
                                  SkillRegistryService skillRegistryService,
                                  SkillExecutionService skillExecutionService) {
        this.apiKeyAuthService = apiKeyAuthService;
        this.concurrencyLimiter = concurrencyLimiter;
        this.traceContextFactory = traceContextFactory;
        this.skillRegistryService = skillRegistryService;
        this.skillExecutionService = skillExecutionService;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> list(HttpServletRequest request) {
        apiKeyAuthService.assertAuthorized(request);
        return ResponseEntity.ok(Map.of("skills", skillRegistryService.listAll()));
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> upsert(@Valid @RequestBody SkillDefinitionUpsertRequest request,
                                                       HttpServletRequest servletRequest) {
        apiKeyAuthService.assertAuthorized(servletRequest);
        SkillDefinition definition = new SkillDefinition(
                request.skillId(),
                request.name(),
                request.description(),
                request.riskLevel() == null ? RiskLevel.MEDIUM : request.riskLevel(),
                request.allowedCallers() == null ? Set.of() : request.allowedCallers(),
                request.toolCodes(),
                request.requiredInputFields(),
                request.resourceScopes(),
                Boolean.TRUE.equals(request.confirmRequired()),
                request.timeoutMillis() == null ? 5000 : request.timeoutMillis()
        );
        skillRegistryService.upsert(definition);
        return ResponseEntity.ok(Map.of("updated", true, "skillId", request.skillId()));
    }

    @DeleteMapping("/{skillId}")
    public ResponseEntity<Map<String, Object>> delete(@PathVariable String skillId,
                                                       HttpServletRequest request) {
        apiKeyAuthService.assertAuthorized(request);
        boolean removed = skillRegistryService.delete(skillId);
        return ResponseEntity.ok(Map.of("removed", removed, "skillId", skillId));
    }

    @PostMapping("/{skillId}/invoke")
    public ResponseEntity<SkillInvokeResponse> invoke(@PathVariable String skillId,
                                                       @Valid @RequestBody SkillInvokeRequest request,
                                                       HttpServletRequest servletRequest) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(servletRequest);

        SkillGatewayResult result = concurrencyLimiter.executeToolCall(() -> {
            TraceContext fallback = traceContextFactory.fromHeaders(servletRequest, request.userId());
            TraceContext traceContext = TraceContext.builder()
                    .traceId(request.traceId() == null ? fallback.traceId() : request.traceId())
                    .tenantId(apiKeyAuthService.resolveTenantId(principal, request.tenantId(), fallback.tenantId()))
                    .agentId(apiKeyAuthService.resolveAgentId(principal, request.agentId(), fallback.agentId()))
                    .sessionId(request.sessionId() == null ? fallback.sessionId() : request.sessionId())
                    .userId(request.userId() == null ? fallback.userId() : request.userId())
                    .build();

            SkillInvocationRequest invocationRequest = new SkillInvocationRequest(
                    traceContext,
                    request.callerAgentId(),
                    apiKeyAuthService.resolveCallerRole(principal, request.callerRole()),
                    skillId,
                    withConfirmation(request.input(), Boolean.TRUE.equals(request.confirmed())),
                    request.idempotencyKey()
            );
            return skillExecutionService.execute(invocationRequest);
        });

        HttpHeaders headers = new HttpHeaders();
        headers.add("x-trace-id", result.traceId());
        headers.add("x-policy-action", result.decision().action().name());
        if (result.decision().reason() != null && !result.decision().reason().isBlank()) {
            headers.add("x-policy-reason", result.decision().reason());
        }

        SkillInvokeResponse response = new SkillInvokeResponse(
                result.traceId(),
                result.skillId(),
                result.decision().action().name(),
                result.decision().riskScore(),
                result.decision().reason(),
                result.response().success(),
                result.response().output(),
                result.response().errorCode(),
                result.response().errorMessage()
        );
        return ResponseEntity.ok().headers(headers).body(response);
    }

    private Map<String, Object> withConfirmation(Map<String, Object> input, boolean confirmed) {
        Map<String, Object> merged = new LinkedHashMap<>();
        if (input != null && !input.isEmpty()) {
            merged.putAll(input);
        }
        if (confirmed) {
            merged.put("__confirm", true);
        }
        return merged;
    }
}
