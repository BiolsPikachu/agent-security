package com.agentsecurity.start.controller;

import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.start.dto.mcp.McpRuntimeScanRequest;
import com.agentsecurity.start.dto.mcp.McpScanResponse;
import com.agentsecurity.start.dto.mcp.McpSchemaScanRequest;
import com.agentsecurity.start.platform.TraceContextFactory;
import com.agentsecurity.start.security.ApiKeyAuthService;
import com.agentsecurity.start.security.GatewayConcurrencyLimiter;
import com.agentsecurity.start.service.McpSecurityScannerService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/mcp")
public class McpSecurityController {

    private final ApiKeyAuthService apiKeyAuthService;
    private final GatewayConcurrencyLimiter concurrencyLimiter;
    private final TraceContextFactory traceContextFactory;
    private final McpSecurityScannerService mcpSecurityScannerService;

    public McpSecurityController(ApiKeyAuthService apiKeyAuthService,
                                 GatewayConcurrencyLimiter concurrencyLimiter,
                                 TraceContextFactory traceContextFactory,
                                 McpSecurityScannerService mcpSecurityScannerService) {
        this.apiKeyAuthService = apiKeyAuthService;
        this.concurrencyLimiter = concurrencyLimiter;
        this.traceContextFactory = traceContextFactory;
        this.mcpSecurityScannerService = mcpSecurityScannerService;
    }

    @PostMapping("/scan/schema")
    public ResponseEntity<McpScanResponse> scanSchema(@Valid @RequestBody McpSchemaScanRequest request,
                                                       HttpServletRequest servletRequest) {
        apiKeyAuthService.assertAuthorized(servletRequest);

        TraceContext traceContext = traceContextFactory.fromHeaders(servletRequest, null);
        McpScanResponse response = concurrencyLimiter.executeToolCall(
                () -> mcpSecurityScannerService.scanSchema(request.tools(), traceContext)
        );

        HttpHeaders headers = new HttpHeaders();
        headers.add("x-trace-id", traceContext.traceId());
        return ResponseEntity.ok().headers(headers).body(response);
    }

    @PostMapping("/scan/runtime")
    public ResponseEntity<McpScanResponse> scanRuntime(@Valid @RequestBody McpRuntimeScanRequest request,
                                                        HttpServletRequest servletRequest) {
        apiKeyAuthService.assertAuthorized(servletRequest);

        TraceContext traceContext = traceContextFactory.fromHeaders(servletRequest, null);
        McpScanResponse response = concurrencyLimiter.executeToolCall(
                () -> mcpSecurityScannerService.scanRuntime(
                        request.serverName(),
                        request.toolName(),
                        request.sampleRequest(),
                        request.sampleResponse(),
                        traceContext
                )
        );

        HttpHeaders headers = new HttpHeaders();
        headers.add("x-trace-id", traceContext.traceId());
        return ResponseEntity.ok().headers(headers).body(response);
    }
}
