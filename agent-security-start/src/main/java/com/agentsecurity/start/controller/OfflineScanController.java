package com.agentsecurity.start.controller;

import com.agentsecurity.common.graph.A2AGraphSnapshot;
import com.agentsecurity.common.scan.ScanReport;
import com.agentsecurity.start.dto.scan.ScanRunRequestDto;
import com.agentsecurity.start.security.ApiKeyAuthService;
import com.agentsecurity.start.service.scan.OfflineScanService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/v1/scan")
public class OfflineScanController {

    private final ApiKeyAuthService apiKeyAuthService;
    private final OfflineScanService offlineScanService;

    public OfflineScanController(ApiKeyAuthService apiKeyAuthService,
                                 OfflineScanService offlineScanService) {
        this.apiKeyAuthService = apiKeyAuthService;
        this.offlineScanService = offlineScanService;
    }

    @PostMapping("/run")
    public ResponseEntity<ScanReport> run(@RequestBody(required = false) ScanRunRequestDto request,
                                          HttpServletRequest servletRequest) {
        apiKeyAuthService.assertAuthorized(servletRequest);
        String tenantId = request == null ? null : request.tenantId();
        String trigger = request == null ? "manual" : request.trigger();
        return ResponseEntity.ok(offlineScanService.runFullScan(tenantId, trigger));
    }

    @GetMapping("/reports")
    public ResponseEntity<Map<String, Object>> listReports(@RequestParam(defaultValue = "20") int limit,
                                                            HttpServletRequest servletRequest) {
        apiKeyAuthService.assertAuthorized(servletRequest);
        int safeLimit = Math.max(1, Math.min(200, limit));
        return ResponseEntity.ok(Map.of(
                "count", safeLimit,
                "reports", offlineScanService.listRecent(safeLimit)
        ));
    }

    @GetMapping("/reports/{reportId}")
    public ResponseEntity<ScanReport> getReport(@PathVariable String reportId,
                                                HttpServletRequest servletRequest) {
        apiKeyAuthService.assertAuthorized(servletRequest);
        return offlineScanService.findByReportId(reportId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/a2a/graph")
    public ResponseEntity<A2AGraphSnapshot> graph(HttpServletRequest servletRequest,
                                                  @RequestParam(defaultValue = "false") boolean rebuild) {
        apiKeyAuthService.assertAuthorized(servletRequest);
        A2AGraphSnapshot snapshot = rebuild
                ? offlineScanService.rebuildGraphOnly()
                : offlineScanService.latestGraph();
        return ResponseEntity.ok(snapshot);
    }
}
