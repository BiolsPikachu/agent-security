package com.agentsecurity.start.controller;

import com.agentsecurity.audit.service.AuditQueryService;
import com.agentsecurity.audit.service.AuditReplayService;
import com.agentsecurity.audit.service.ReplayResult;
import com.agentsecurity.common.audit.TraceSnapshot;
import com.agentsecurity.start.security.ApiKeyAuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/v1/audit")
public class AuditController {

    private final ApiKeyAuthService apiKeyAuthService;
    private final AuditQueryService auditQueryService;
    private final AuditReplayService auditReplayService;

    public AuditController(ApiKeyAuthService apiKeyAuthService,
                           AuditQueryService auditQueryService,
                           AuditReplayService auditReplayService) {
        this.apiKeyAuthService = apiKeyAuthService;
        this.auditQueryService = auditQueryService;
        this.auditReplayService = auditReplayService;
    }

    @GetMapping("/{traceId}")
    public ResponseEntity<TraceSnapshot> queryTrace(@PathVariable("traceId") String traceId,
                                                    HttpServletRequest request) {
        apiKeyAuthService.assertAuthorized(request);
        return ResponseEntity.ok(auditQueryService.queryTrace(traceId));
    }

    @PostMapping("/{traceId}/replay")
    public ResponseEntity<Map<String, Object>> replay(@PathVariable("traceId") String traceId,
                                                      HttpServletRequest request) {
        apiKeyAuthService.assertAuthorized(request);
        ReplayResult replayResult = auditReplayService.replay(traceId);
        return ResponseEntity.ok(Map.of(
                "traceId", replayResult.traceId(),
                "success", replayResult.success(),
                "message", replayResult.message(),
                "replayedAt", replayResult.replayedAt().toString(),
                "eventCount", replayResult.snapshot().events().size(),
                "replayData", replayResult.replayData()
        ));
    }
}
