package com.agentsecurity.start.controller;

import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.control.AgentRegistration;
import com.agentsecurity.common.control.McpScanTask;
import com.agentsecurity.common.control.McpTaskMode;
import com.agentsecurity.common.control.PlatformConnection;
import com.agentsecurity.common.scan.ScanReport;
import com.agentsecurity.start.dto.control.ControlRunMcpTaskRequest;
import com.agentsecurity.start.dto.control.ControlUpsertAgentRegistrationRequest;
import com.agentsecurity.start.dto.control.ControlUpsertMcpScanTaskRequest;
import com.agentsecurity.start.dto.control.ControlUpsertPlatformConnectionRequest;
import com.agentsecurity.start.exception.UnauthorizedException;
import com.agentsecurity.start.platform.TraceContextFactory;
import com.agentsecurity.start.security.ApiKeyAuthService;
import com.agentsecurity.start.security.AuthPrincipal;
import com.agentsecurity.start.service.control.ControlCenterService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/v1/control")
public class ControlCenterController {

    private final ApiKeyAuthService apiKeyAuthService;
    private final TraceContextFactory traceContextFactory;
    private final ControlCenterService controlCenterService;

    public ControlCenterController(ApiKeyAuthService apiKeyAuthService,
                                   TraceContextFactory traceContextFactory,
                                   ControlCenterService controlCenterService) {
        this.apiKeyAuthService = apiKeyAuthService;
        this.traceContextFactory = traceContextFactory;
        this.controlCenterService = controlCenterService;
    }

    @GetMapping("/overview")
    public ResponseEntity<Map<String, Object>> overview(@RequestParam(required = false) String tenantId,
                                                         HttpServletRequest request) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(request);
        return ResponseEntity.ok(controlCenterService.overview(resolveTenant(principal, tenantId)));
    }

    @GetMapping("/coverage")
    public ResponseEntity<Map<String, Object>> coverage(@RequestParam(required = false) String tenantId,
                                                         @RequestParam(defaultValue = "false") boolean refreshWorkspace,
                                                         HttpServletRequest request) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(request);
        return ResponseEntity.ok(controlCenterService.coverage(resolveTenant(principal, tenantId), refreshWorkspace));
    }

    @GetMapping("/platform-connections")
    public ResponseEntity<Map<String, Object>> listPlatformConnections(@RequestParam(required = false) String tenantId,
                                                                        HttpServletRequest request) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(request);
        var connections = controlCenterService.listPlatformConnections(resolveTenant(principal, tenantId));
        return ResponseEntity.ok(Map.of(
                "count", connections.size(),
                "items", connections
        ));
    }

    @GetMapping("/platform-connections/{connectionId}")
    public ResponseEntity<PlatformConnection> getPlatformConnection(@PathVariable String connectionId,
                                                                     HttpServletRequest request) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(request);
        return controlCenterService.getPlatformConnection(connectionId)
                .filter(connection -> tenantAllowed(principal, connection.tenantId()))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/platform-connections")
    public ResponseEntity<PlatformConnection> upsertPlatformConnection(@Valid @RequestBody ControlUpsertPlatformConnectionRequest request,
                                                                        HttpServletRequest servletRequest) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(servletRequest);
        PlatformConnection draft = new PlatformConnection(
                request.connectionId(),
                resolveTenant(principal, request.tenantId()),
                request.name(),
                request.platformType(),
                request.adapterPluginId(),
                request.baseUrl(),
                request.authType(),
                request.defaultHeaders(),
                request.authConfig(),
                request.enabled() == null || request.enabled(),
                request.description(),
                request.tags(),
                Instant.now(),
                Instant.now(),
                Instant.EPOCH
        );
        return ResponseEntity.ok(controlCenterService.upsertPlatformConnection(draft));
    }

    @PostMapping("/platform-connections/{connectionId}/sync")
    public ResponseEntity<Map<String, Object>> syncPlatformConnection(@PathVariable String connectionId,
                                                                      HttpServletRequest request) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(request);
        return controlCenterService.syncPlatformConnection(connectionId)
                .filter(result -> tenantAllowed(principal, result.connection().tenantId()))
                .map(result -> ResponseEntity.ok(Map.of(
                        "connection", result.connection(),
                        "summary", Map.of(
                                "syncMode", result.syncMode(),
                                "configuredApps", result.configuredApps(),
                                "syncedAgents", result.syncedAgents(),
                                "skippedApps", result.skippedApps(),
                                "failedApps", result.failedApps(),
                                "prunedAgents", result.prunedAgents(),
                                "syncedAt", result.syncedAt(),
                                "appResults", result.appResults()
                        )
                )))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/platform-connections/{connectionId}")
    public ResponseEntity<Map<String, Object>> deletePlatformConnection(@PathVariable String connectionId,
                                                                         HttpServletRequest request) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(request);
        boolean allowDelete = controlCenterService.getPlatformConnection(connectionId)
                .map(connection -> tenantAllowed(principal, connection.tenantId()))
                .orElse(false);
        if (!allowDelete) {
            return ResponseEntity.notFound().build();
        }
        boolean deleted = controlCenterService.deletePlatformConnection(connectionId);
        return deleted
                ? ResponseEntity.ok(Map.of("deleted", true, "connectionId", connectionId))
                : ResponseEntity.notFound().build();
    }

    @GetMapping("/agents")
    public ResponseEntity<Map<String, Object>> listAgents(@RequestParam(required = false) String tenantId,
                                                           @RequestParam(required = false) String connectionId,
                                                           HttpServletRequest request) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(request);
        var agents = controlCenterService.listAgents(resolveTenant(principal, tenantId), connectionId);
        return ResponseEntity.ok(Map.of(
                "count", agents.size(),
                "items", agents
        ));
    }

    @GetMapping("/agents/{agentId}")
    public ResponseEntity<AgentRegistration> getAgent(@PathVariable String agentId,
                                                       HttpServletRequest request) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(request);
        return controlCenterService.getAgent(agentId)
                .filter(agent -> tenantAllowed(principal, agent.tenantId()))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/agents")
    public ResponseEntity<AgentRegistration> upsertAgent(@Valid @RequestBody ControlUpsertAgentRegistrationRequest request,
                                                          HttpServletRequest servletRequest) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(servletRequest);
        AgentRegistration draft = new AgentRegistration(
                request.agentId(),
                resolveTenant(principal, request.tenantId()),
                request.connectionId(),
                request.externalAgentId(),
                request.agentName(),
                request.runtimeType(),
                request.enabled() == null || request.enabled(),
                request.labels(),
                request.metadata(),
                Instant.now(),
                Instant.now(),
                Instant.EPOCH
        );
        return ResponseEntity.ok(controlCenterService.upsertAgent(draft));
    }

    @DeleteMapping("/agents/{agentId}")
    public ResponseEntity<Map<String, Object>> deleteAgent(@PathVariable String agentId,
                                                            HttpServletRequest request) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(request);
        boolean allowDelete = controlCenterService.getAgent(agentId)
                .map(agent -> tenantAllowed(principal, agent.tenantId()))
                .orElse(false);
        if (!allowDelete) {
            return ResponseEntity.notFound().build();
        }
        boolean deleted = controlCenterService.deleteAgent(agentId);
        return deleted
                ? ResponseEntity.ok(Map.of("deleted", true, "agentId", agentId))
                : ResponseEntity.notFound().build();
    }

    @PostMapping("/agents/{agentId}/scan/static")
    public ResponseEntity<ScanReport> scanAgentStatic(@PathVariable String agentId,
                                                       HttpServletRequest request) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(request);
        boolean allowed = controlCenterService.getAgent(agentId)
                .map(agent -> tenantAllowed(principal, agent.tenantId()))
                .orElse(false);
        if (!allowed) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(controlCenterService.scanAgentStatic(agentId));
    }

    @GetMapping("/mcp/tasks")
    public ResponseEntity<Map<String, Object>> listMcpTasks(@RequestParam(required = false) String tenantId,
                                                             @RequestParam(required = false) String agentId,
                                                             HttpServletRequest request) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(request);
        var tasks = controlCenterService.listMcpTasks(resolveTenant(principal, tenantId), agentId);
        return ResponseEntity.ok(Map.of(
                "count", tasks.size(),
                "items", tasks
        ));
    }

    @GetMapping("/mcp/tasks/{taskId}")
    public ResponseEntity<McpScanTask> getMcpTask(@PathVariable String taskId,
                                                   HttpServletRequest request) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(request);
        return controlCenterService.getMcpTask(taskId)
                .filter(task -> tenantAllowed(principal, task.tenantId()))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/mcp/tasks")
    public ResponseEntity<McpScanTask> upsertMcpTask(@Valid @RequestBody ControlUpsertMcpScanTaskRequest request,
                                                      HttpServletRequest servletRequest) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(servletRequest);
        McpScanTask draft = new McpScanTask(
                request.taskId(),
                resolveTenant(principal, request.tenantId()),
                request.name(),
                request.connectionId(),
                request.agentId(),
                parseTaskMode(request.mode()),
                request.enabled() == null || request.enabled(),
                request.intervalSeconds() == null ? 300 : request.intervalSeconds(),
                request.riskThreshold() == null ? 70 : request.riskThreshold(),
                request.autoRemediation() != null && request.autoRemediation(),
                request.description(),
                request.tags(),
                request.schemaTools(),
                request.runtimeProbes(),
                Instant.now(),
                Instant.EPOCH,
                "",
                Instant.now(),
                Instant.now()
        );
        return ResponseEntity.ok(controlCenterService.upsertMcpTask(draft));
    }

    @PostMapping("/mcp/tasks/{taskId}/enable")
    public ResponseEntity<McpScanTask> enableMcpTask(@PathVariable String taskId,
                                                      @RequestParam(defaultValue = "true") boolean enabled,
                                                      HttpServletRequest request) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(request);
        boolean allowed = controlCenterService.getMcpTask(taskId)
                .map(task -> tenantAllowed(principal, task.tenantId()))
                .orElse(false);
        if (!allowed) {
            return ResponseEntity.notFound().build();
        }
        return controlCenterService.setTaskEnabled(taskId, enabled)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/mcp/tasks/{taskId}")
    public ResponseEntity<Map<String, Object>> deleteMcpTask(@PathVariable String taskId,
                                                              HttpServletRequest request) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(request);
        boolean allowed = controlCenterService.getMcpTask(taskId)
                .map(task -> tenantAllowed(principal, task.tenantId()))
                .orElse(false);
        if (!allowed) {
            return ResponseEntity.notFound().build();
        }
        boolean deleted = controlCenterService.deleteMcpTask(taskId);
        return deleted
                ? ResponseEntity.ok(Map.of("deleted", true, "taskId", taskId))
                : ResponseEntity.notFound().build();
    }

    @PostMapping("/mcp/tasks/{taskId}/run")
    public ResponseEntity<Map<String, Object>> runMcpTaskNow(@PathVariable String taskId,
                                                              @RequestBody(required = false) ControlRunMcpTaskRequest request,
                                                              HttpServletRequest servletRequest) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(servletRequest);
        boolean allowed = controlCenterService.getMcpTask(taskId)
                .map(task -> tenantAllowed(principal, task.tenantId()))
                .orElse(false);
        if (!allowed) {
            return ResponseEntity.notFound().build();
        }
        TraceContext traceContext = traceContextFactory.fromHeaders(servletRequest, principal.userId());
        String triggeredBy = request == null || request.triggeredBy() == null || request.triggeredBy().isBlank()
                ? principal.userId()
                : request.triggeredBy();

        return controlCenterService.runMcpTaskNow(taskId, triggeredBy, traceContext)
                .map(run -> ResponseEntity.ok(Map.<String, Object>of("run", run)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/mcp/tasks/{taskId}/runs")
    public ResponseEntity<Map<String, Object>> listTaskRuns(@PathVariable String taskId,
                                                             @RequestParam(defaultValue = "20") int limit,
                                                             HttpServletRequest request) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(request);
        boolean allowed = controlCenterService.getMcpTask(taskId)
                .map(task -> tenantAllowed(principal, task.tenantId()))
                .orElse(false);
        if (!allowed) {
            return ResponseEntity.notFound().build();
        }
        int safeLimit = Math.max(1, Math.min(200, limit));
        var runs = controlCenterService.listTaskRuns(taskId, safeLimit);
        return ResponseEntity.ok(Map.of(
                "count", runs.size(),
                "items", runs
        ));
    }

    @GetMapping("/mcp/runs")
    public ResponseEntity<Map<String, Object>> listTenantRecentRuns(@RequestParam(required = false) String tenantId,
                                                                     @RequestParam(defaultValue = "20") int limit,
                                                                     HttpServletRequest request) {
        AuthPrincipal principal = apiKeyAuthService.assertAuthorized(request);
        int safeLimit = Math.max(1, Math.min(200, limit));
        var runs = controlCenterService.listRecentRunsByTenant(resolveTenant(principal, tenantId), safeLimit);
        return ResponseEntity.ok(Map.of(
                "count", runs.size(),
                "items", runs
        ));
    }

    private McpTaskMode parseTaskMode(String mode) {
        if (mode == null || mode.isBlank()) {
            return McpTaskMode.FULL;
        }
        try {
            return McpTaskMode.valueOf(mode.trim().toUpperCase());
        } catch (Exception exception) {
            throw new IllegalArgumentException("invalid mode, expected one of: SCHEMA, RUNTIME, FULL");
        }
    }

    private String resolveTenant(AuthPrincipal principal, String tenantId) {
        if (principal == null || principal.tenantId() == null || principal.tenantId().isBlank()) {
            return tenantId;
        }
        if (tenantId == null || tenantId.isBlank()) {
            return principal.tenantId();
        }
        if (!tenantId.trim().equalsIgnoreCase(principal.tenantId())) {
            throw new UnauthorizedException("abac denied: tenant mismatch");
        }
        return tenantId;
    }

    private boolean tenantAllowed(AuthPrincipal principal, String resourceTenantId) {
        if (principal == null || principal.tenantId() == null || principal.tenantId().isBlank()) {
            return true;
        }
        if (resourceTenantId == null || resourceTenantId.isBlank()) {
            return false;
        }
        return principal.tenantId().trim().toLowerCase(Locale.ROOT)
                .equals(resourceTenantId.trim().toLowerCase(Locale.ROOT));
    }
}
