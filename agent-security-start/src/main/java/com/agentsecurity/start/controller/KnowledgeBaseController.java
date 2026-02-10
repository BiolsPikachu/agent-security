package com.agentsecurity.start.controller;

import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.kb.KnowledgeChunk;
import com.agentsecurity.common.kb.KnowledgeChunkStatus;
import com.agentsecurity.start.dto.kb.KnowledgeChunkDecisionDto;
import com.agentsecurity.start.dto.kb.KnowledgeChunkIngestRequest;
import com.agentsecurity.start.dto.kb.KnowledgeChunkQuarantineRequest;
import com.agentsecurity.start.dto.kb.KnowledgeChunkRetrieveRequest;
import com.agentsecurity.start.platform.TraceContextFactory;
import com.agentsecurity.start.security.ApiKeyAuthService;
import com.agentsecurity.start.security.GatewayConcurrencyLimiter;
import com.agentsecurity.start.service.KnowledgeBaseDecisionResult;
import com.agentsecurity.start.service.KnowledgeBaseSecurityService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/v1/kb")
public class KnowledgeBaseController {

    private final ApiKeyAuthService apiKeyAuthService;
    private final GatewayConcurrencyLimiter concurrencyLimiter;
    private final TraceContextFactory traceContextFactory;
    private final KnowledgeBaseSecurityService knowledgeBaseSecurityService;

    public KnowledgeBaseController(ApiKeyAuthService apiKeyAuthService,
                                   GatewayConcurrencyLimiter concurrencyLimiter,
                                   TraceContextFactory traceContextFactory,
                                   KnowledgeBaseSecurityService knowledgeBaseSecurityService) {
        this.apiKeyAuthService = apiKeyAuthService;
        this.concurrencyLimiter = concurrencyLimiter;
        this.traceContextFactory = traceContextFactory;
        this.knowledgeBaseSecurityService = knowledgeBaseSecurityService;
    }

    @PostMapping("/chunks/ingest")
    public ResponseEntity<KnowledgeChunkDecisionDto> ingest(@Valid @RequestBody KnowledgeChunkIngestRequest request,
                                                             HttpServletRequest servletRequest) {
        apiKeyAuthService.assertAuthorized(servletRequest);

        TraceContext fallback = traceContextFactory.fromHeaders(servletRequest, request.userId());
        TraceContext traceContext = TraceContext.builder()
                .traceId(request.traceId() == null ? fallback.traceId() : request.traceId())
                .tenantId(request.tenantId() == null ? fallback.tenantId() : request.tenantId())
                .agentId(request.agentId() == null ? fallback.agentId() : request.agentId())
                .sessionId(request.sessionId() == null ? fallback.sessionId() : request.sessionId())
                .userId(request.userId() == null ? fallback.userId() : request.userId())
                .build();

        KnowledgeBaseDecisionResult result = concurrencyLimiter.executeToolCall(
                () -> knowledgeBaseSecurityService.ingest(request, traceContext)
        );

        HttpHeaders headers = new HttpHeaders();
        headers.add("x-trace-id", traceContext.traceId());
        return ResponseEntity.ok().headers(headers).body(toDecisionDto(result));
    }

    @PostMapping("/chunks/retrieve")
    public ResponseEntity<Map<String, Object>> retrieve(@Valid @RequestBody KnowledgeChunkRetrieveRequest request,
                                                         HttpServletRequest servletRequest) {
        apiKeyAuthService.assertAuthorized(servletRequest);

        TraceContext fallback = traceContextFactory.fromHeaders(servletRequest, request.userId());
        TraceContext traceContext = TraceContext.builder()
                .traceId(request.traceId() == null ? fallback.traceId() : request.traceId())
                .tenantId(request.tenantId() == null ? fallback.tenantId() : request.tenantId())
                .agentId(request.agentId() == null ? fallback.agentId() : request.agentId())
                .sessionId(request.sessionId() == null ? fallback.sessionId() : request.sessionId())
                .userId(request.userId() == null ? fallback.userId() : request.userId())
                .build();

        List<KnowledgeBaseDecisionResult> results = concurrencyLimiter.executeToolCall(
                () -> knowledgeBaseSecurityService.retrieveSafeChunks(request.docId(), traceContext, request.includeQuarantined())
        );

        List<KnowledgeChunkDecisionDto> chunks = results.stream().map(this::toDecisionDto).toList();

        HttpHeaders headers = new HttpHeaders();
        headers.add("x-trace-id", traceContext.traceId());
        return ResponseEntity.ok().headers(headers).body(Map.of(
                "traceId", traceContext.traceId(),
                "docId", request.docId(),
                "chunkCount", chunks.size(),
                "chunks", chunks
        ));
    }

    @PostMapping("/chunks/{chunkId}/quarantine")
    public ResponseEntity<Map<String, Object>> quarantine(@PathVariable String chunkId,
                                                           @RequestBody(required = false) KnowledgeChunkQuarantineRequest request,
                                                           HttpServletRequest servletRequest) {
        apiKeyAuthService.assertAuthorized(servletRequest);
        int riskScore = request == null || request.riskScore() == null ? 85 : request.riskScore();
        String reason = request == null || request.reason() == null || request.reason().isBlank()
                ? "manual quarantine"
                : request.reason();

        boolean updated = knowledgeBaseSecurityService.quarantineChunk(chunkId, riskScore, reason);
        return ResponseEntity.ok(Map.of(
                "chunkId", chunkId,
                "updated", updated,
                "status", updated ? KnowledgeChunkStatus.QUARANTINED.name() : "NOT_FOUND"
        ));
    }

    @GetMapping("/chunks")
    public ResponseEntity<Map<String, Object>> listByStatus(@RequestParam(defaultValue = "ACTIVE") String status,
                                                             HttpServletRequest servletRequest) {
        apiKeyAuthService.assertAuthorized(servletRequest);

        KnowledgeChunkStatus knowledgeChunkStatus;
        try {
            knowledgeChunkStatus = KnowledgeChunkStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (Exception exception) {
            throw new IllegalArgumentException("invalid status: " + status);
        }

        List<KnowledgeChunkDecisionDto> chunks = knowledgeBaseSecurityService.listByStatus(knowledgeChunkStatus)
                .stream()
                .map(this::toDecisionDto)
                .toList();

        return ResponseEntity.ok(Map.of(
                "status", knowledgeChunkStatus.name(),
                "chunkCount", chunks.size(),
                "chunks", chunks
        ));
    }

    private KnowledgeChunkDecisionDto toDecisionDto(KnowledgeBaseDecisionResult result) {
        return toDecisionDto(result.chunk(), result.decision().riskScore(), result.decision().reason());
    }

    private KnowledgeChunkDecisionDto toDecisionDto(KnowledgeChunk chunk) {
        return toDecisionDto(chunk, chunk.riskScore(), chunk.riskReason());
    }

    private KnowledgeChunkDecisionDto toDecisionDto(KnowledgeChunk chunk, int riskScore, String reason) {
        return new KnowledgeChunkDecisionDto(
                chunk.chunkId(),
                chunk.docId(),
                chunk.version(),
                chunk.status(),
                riskScore,
                reason,
                chunk.metadata(),
                chunk.content()
        );
    }
}
