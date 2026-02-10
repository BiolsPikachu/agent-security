package com.agentsecurity.start.service.control;

import com.agentsecurity.common.audit.AuditEvent;
import com.agentsecurity.common.audit.AuditEventType;
import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.control.AgentRegistration;
import com.agentsecurity.common.control.McpRuntimeProbe;
import com.agentsecurity.common.control.McpScanTask;
import com.agentsecurity.common.control.McpScanTaskRun;
import com.agentsecurity.common.control.McpScanTaskRunStatus;
import com.agentsecurity.common.control.McpTaskMode;
import com.agentsecurity.common.control.PlatformConnection;
import com.agentsecurity.common.mcp.McpRiskFinding;
import com.agentsecurity.common.mcp.McpToolDescriptor;
import com.agentsecurity.common.policy.RiskLevel;
import com.agentsecurity.common.scan.ScanFinding;
import com.agentsecurity.common.scan.ScanReport;
import com.agentsecurity.common.scan.ScanStatus;
import com.agentsecurity.common.scan.ScanTargetType;
import com.agentsecurity.start.config.properties.GatewayRuntimeProperties;
import com.agentsecurity.start.dto.mcp.McpScanResponse;
import com.agentsecurity.start.dto.platform.UniversalStaticScanRequest;
import com.agentsecurity.start.plugin.PlatformAdapterPlugin;
import com.agentsecurity.start.plugin.PlatformPluginRegistry;
import com.agentsecurity.start.service.McpSecurityScannerService;
import com.agentsecurity.start.service.platform.UniversalPlatformScanService;
import com.agentsecurity.storage.api.AgentRegistrationStore;
import com.agentsecurity.storage.api.AuditEventStore;
import com.agentsecurity.storage.api.McpScanTaskRunStore;
import com.agentsecurity.storage.api.McpScanTaskStore;
import com.agentsecurity.storage.api.PlatformConnectionStore;
import com.agentsecurity.storage.api.ScanReportStore;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public class ControlCenterService {

    private final GatewayRuntimeProperties properties;
    private final PlatformConnectionStore platformConnectionStore;
    private final AgentRegistrationStore agentRegistrationStore;
    private final AuditEventStore auditEventStore;
    private final McpScanTaskStore mcpScanTaskStore;
    private final McpScanTaskRunStore mcpScanTaskRunStore;
    private final ScanReportStore scanReportStore;
    private final McpSecurityScannerService mcpSecurityScannerService;
    private final UniversalPlatformScanService universalPlatformScanService;
    private final PlatformPluginRegistry platformPluginRegistry;
    private final DifyServiceCatalogSyncService difyServiceCatalogSyncService;
    private final DifyWorkspaceCatalogSyncService difyWorkspaceCatalogSyncService;

    public ControlCenterService(GatewayRuntimeProperties properties,
                                PlatformConnectionStore platformConnectionStore,
                                AgentRegistrationStore agentRegistrationStore,
                                AuditEventStore auditEventStore,
                                McpScanTaskStore mcpScanTaskStore,
                                McpScanTaskRunStore mcpScanTaskRunStore,
                                ScanReportStore scanReportStore,
                                McpSecurityScannerService mcpSecurityScannerService,
                                UniversalPlatformScanService universalPlatformScanService,
                                PlatformPluginRegistry platformPluginRegistry,
                                DifyServiceCatalogSyncService difyServiceCatalogSyncService,
                                DifyWorkspaceCatalogSyncService difyWorkspaceCatalogSyncService) {
        this.properties = properties;
        this.platformConnectionStore = platformConnectionStore;
        this.agentRegistrationStore = agentRegistrationStore;
        this.auditEventStore = auditEventStore;
        this.mcpScanTaskStore = mcpScanTaskStore;
        this.mcpScanTaskRunStore = mcpScanTaskRunStore;
        this.scanReportStore = scanReportStore;
        this.mcpSecurityScannerService = mcpSecurityScannerService;
        this.universalPlatformScanService = universalPlatformScanService;
        this.platformPluginRegistry = platformPluginRegistry;
        this.difyServiceCatalogSyncService = difyServiceCatalogSyncService;
        this.difyWorkspaceCatalogSyncService = difyWorkspaceCatalogSyncService;
    }

    public Map<String, Object> overview(String tenantId) {
        String resolvedTenant = normalizeTenant(tenantId);
        Collection<PlatformConnection> connections = platformConnectionStore.findByTenant(resolvedTenant);
        Collection<AgentRegistration> agents = agentRegistrationStore.findByTenant(resolvedTenant);
        Collection<McpScanTask> tasks = mcpScanTaskStore.findByTenant(resolvedTenant);
        Collection<McpScanTaskRun> recentRuns = mcpScanTaskRunStore.findByTenant(resolvedTenant, 20);
        int overviewAuditLimit = Math.max(100, properties.getControl().getOverviewAuditLimit());
        List<AuditEvent> recentAuditEvents = filterEventsByTenant(
                resolvedTenant,
                auditEventStore.queryRecent(overviewAuditLimit)
        );

        Map<String, Long> eventTypeCounts = countByEventType(recentAuditEvents);
        Map<String, Long> flowTypeCounts = countByFlowType(recentAuditEvents);
        Map<String, Long> requestTypeCounts = countByRequestType(recentAuditEvents);
        Map<String, Long> decisionCounts = countByDecision(recentAuditEvents);
        Map<String, Long> sourceCounts = countBySource(recentAuditEvents);
        List<Map<String, Object>> traceFlows = buildRecentTraceFlows(recentAuditEvents, 20);

        long enabledConnections = connections.stream().filter(PlatformConnection::enabled).count();
        long enabledAgents = agents.stream().filter(AgentRegistration::enabled).count();
        long enabledTasks = tasks.stream().filter(McpScanTask::enabled).count();
        int maxRisk = recentRuns.stream().mapToInt(McpScanTaskRun::totalRiskScore).max().orElse(0);
        long blockedRuns = recentRuns.stream()
                .filter(run -> "BLOCK".equalsIgnoreCase(run.decision()) || run.status() == McpScanTaskRunStatus.FAILED)
                .count();

        Map<String, Object> overview = new LinkedHashMap<>();
        overview.put("tenantId", resolvedTenant);
        overview.put("platformConnectionCount", connections.size());
        overview.put("platformConnectionEnabledCount", enabledConnections);
        overview.put("agentCount", agents.size());
        overview.put("agentEnabledCount", enabledAgents);
        overview.put("mcpTaskCount", tasks.size());
        overview.put("mcpTaskEnabledCount", enabledTasks);
        overview.put("recentRunCount", recentRuns.size());
        overview.put("recentRunMaxRisk", maxRisk);
        overview.put("recentRunBlockedOrFailedCount", blockedRuns);
        overview.put("recentAuditLimit", overviewAuditLimit);
        overview.put("recentAuditEventCount", recentAuditEvents.size());
        overview.put("recentTraceCount", traceFlows.size());
        overview.put("recentEventTypeCounts", eventTypeCounts);
        overview.put("recentFlowTypeCounts", flowTypeCounts);
        overview.put("recentRequestTypeCounts", requestTypeCounts);
        overview.put("recentDecisionCounts", decisionCounts);
        overview.put("recentSourceCounts", topCountMap(sourceCounts, 10));
        overview.put("recentTopModels", topPayloadFieldCounts(recentAuditEvents, "model", 6));
        overview.put("recentTopTools", topPayloadFieldCounts(recentAuditEvents, "toolName", 6));
        overview.put("recentTopSkills", topPayloadFieldCounts(recentAuditEvents, "skillId", 6));
        overview.put("recentTopPolicyRules", topPolicyRuleHits(recentAuditEvents, 10));
        overview.put("recentTraceFlows", traceFlows);
        overview.put("adapters", platformPluginRegistry.adapters().stream()
                .map(adapter -> Map.of(
                        "pluginId", adapter.pluginId(),
                        "displayName", adapter.displayName(),
                        "platforms", adapter.supportedPlatforms()
                ))
                .toList());
        return overview;
    }

    public Map<String, Object> coverage(String tenantId, boolean refreshWorkspace) {
        String resolvedTenant = normalizeTenant(tenantId);
        Collection<PlatformConnection> connections = platformConnectionStore.findByTenant(resolvedTenant);
        Collection<AgentRegistration> tenantAgents = agentRegistrationStore.findByTenant(resolvedTenant);

        int overviewAuditLimit = Math.max(100, properties.getControl().getOverviewAuditLimit());
        List<AuditEvent> recentAuditEvents = filterEventsByTenant(
                resolvedTenant,
                auditEventStore.queryRecent(overviewAuditLimit)
        );
        Map<String, Long> requestTypeCounts = countByRequestType(recentAuditEvents);
        Map<String, Long> flowTypeCounts = countByFlowType(recentAuditEvents);

        List<String> expectedRequestTypes = List.of("model", "tool", "skill", "a2a", "mcp-scan");
        List<String> expectedFlowTypes = List.of("model", "tool", "skill", "a2a", "mcp", "kb");
        Map<String, Object> requestCoverage = buildCoverageDimension("request", expectedRequestTypes, requestTypeCounts);
        Map<String, Object> flowCoverage = buildCoverageDimension("flow", expectedFlowTypes, flowTypeCounts);

        List<Map<String, Object>> difyConnections = new ArrayList<>();
        int totalExpectedApps = 0;
        int totalManagedAgents = 0;
        int totalEnabledManagedAgents = 0;
        int connectionErrors = 0;

        for (PlatformConnection connection : connections) {
            if (!"dify".equalsIgnoreCase(normalizePlatform(connection.platformType()))) {
                continue;
            }
            List<AgentRegistration> connectionAgents = tenantAgents.stream()
                    .filter(agent -> connection.connectionId().equalsIgnoreCase(agent.connectionId()))
                    .toList();
            long managedAgents = connectionAgents.stream().filter(this::isDifyManagedAgent).count();
            long enabledManagedAgents = connectionAgents.stream()
                    .filter(this::isDifyManagedAgent)
                    .filter(AgentRegistration::enabled)
                    .count();
            totalManagedAgents += (int) managedAgents;
            totalEnabledManagedAgents += (int) enabledManagedAgents;

            Map<String, Object> connectionCoverage = new LinkedHashMap<>();
            connectionCoverage.put("connectionId", connection.connectionId());
            connectionCoverage.put("connectionName", connection.name());
            connectionCoverage.put("enabled", connection.enabled());
            connectionCoverage.put("managedAgents", managedAgents);
            connectionCoverage.put("enabledManagedAgents", enabledManagedAgents);

            Map<String, Object> authConfig = connection.authConfig();
            Map<String, Object> lastSyncSummary = asObjectMap(authConfig.get("lastSyncSummary"));
            connectionCoverage.put("lastSyncSummary", lastSyncSummary);
            connectionCoverage.put("syncMode", firstNonBlank(
                    stringValue(lastSyncSummary.get("syncMode")),
                    "unknown"
            ));

            int expectedApps = 0;
            String source = "none";
            String sourceStatus = "N/A";
            String errorMessage = null;

            if (hasWorkspaceCatalogConfig(authConfig)) {
                source = "workspaceCatalog";
                if (refreshWorkspace) {
                    try {
                        Map<String, Object> workspaceCatalog = asObjectMap(authConfig.get("workspaceCatalog"));
                        DifyWorkspaceCatalogSyncService.WorkspaceCatalogSnapshot snapshot =
                                difyWorkspaceCatalogSyncService.fetchWorkspaceCatalog(workspaceCatalog);
                        expectedApps = snapshot.apps().size();
                        sourceStatus = "LIVE";
                        connectionCoverage.put("workspaceTenantFilter", firstNonBlank(snapshot.tenantIdFilter(), ""));
                        connectionCoverage.put("workspaceModeCounts", countModes(snapshot.apps()));
                    } catch (Exception exception) {
                        sourceStatus = "ERROR";
                        errorMessage = firstNonBlank(exception.getMessage(), "workspace query failed");
                        connectionErrors += 1;
                    }
                } else {
                    expectedApps = asInteger(lastSyncSummary.get("configuredApps")) == null
                            ? 0
                            : Math.max(0, asInteger(lastSyncSummary.get("configuredApps")));
                    sourceStatus = "CACHED";
                }
            } else if (hasServiceCatalogApps(authConfig)) {
                source = "serviceCatalog";
                Map<String, Object> serviceCatalog = authConfig.get("serviceCatalog") instanceof Map<?, ?> map
                        ? asObjectMap(map)
                        : authConfig;
                expectedApps = listOfMaps(serviceCatalog.get("apps")).size();
                sourceStatus = "CONFIG";
            }

            totalExpectedApps += Math.max(0, expectedApps);
            connectionCoverage.put("expectedApps", expectedApps);
            connectionCoverage.put("source", source);
            connectionCoverage.put("sourceStatus", sourceStatus);
            if (errorMessage != null) {
                connectionCoverage.put("error", errorMessage);
            }

            int gap = Math.max(0, expectedApps - (int) managedAgents);
            connectionCoverage.put("gapApps", gap);
            connectionCoverage.put("assetCoverageRatio", ratio(managedAgents, expectedApps));
            difyConnections.add(connectionCoverage);
        }

        double requestRatio = ratio(
                ((Number) requestCoverage.get("hitCount")).longValue(),
                ((Number) requestCoverage.get("expectedCount")).longValue()
        );
        double flowRatio = ratio(
                ((Number) flowCoverage.get("hitCount")).longValue(),
                ((Number) flowCoverage.get("expectedCount")).longValue()
        );
        double assetRatio = ratio(totalManagedAgents, totalExpectedApps);
        double overallRatio = (requestRatio * 0.45D) + (flowRatio * 0.25D) + (assetRatio * 0.30D);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("tenantId", resolvedTenant);
        summary.put("refreshedWorkspaceCatalog", refreshWorkspace);
        summary.put("recentAuditLimit", overviewAuditLimit);
        summary.put("recentAuditEventCount", recentAuditEvents.size());
        summary.put("difyConnectionCount", difyConnections.size());
        summary.put("connectionErrorCount", connectionErrors);
        summary.put("expectedApps", totalExpectedApps);
        summary.put("managedAgents", totalManagedAgents);
        summary.put("enabledManagedAgents", totalEnabledManagedAgents);
        summary.put("assetCoverageRatio", assetRatio);
        summary.put("overallCoverageRatio", overallRatio);
        summary.put("overallCoverageScore", Math.round(overallRatio * 100.0D));

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("summary", summary);
        report.put("requestCoverage", requestCoverage);
        report.put("flowCoverage", flowCoverage);
        report.put("difyConnections", difyConnections);
        report.put("expectedRequestTypes", expectedRequestTypes);
        report.put("expectedFlowTypes", expectedFlowTypes);
        return report;
    }

    public Collection<PlatformConnection> listPlatformConnections(String tenantId) {
        String resolvedTenant = normalizeTenant(tenantId);
        return platformConnectionStore.findByTenant(resolvedTenant).stream()
                .sorted(Comparator.comparing(PlatformConnection::updatedAt).reversed())
                .toList();
    }

    public Optional<PlatformConnection> getPlatformConnection(String connectionId) {
        return platformConnectionStore.findById(connectionId);
    }

    public PlatformConnection upsertPlatformConnection(PlatformConnection draft) {
        String adapterPluginId = resolveAdapterPluginId(draft.platformType(), draft.adapterPluginId());
        Instant now = Instant.now();
        PlatformConnection existing = platformConnectionStore.findById(draft.connectionId()).orElse(null);

        PlatformConnection saved = new PlatformConnection(
                draft.connectionId(),
                normalizeTenant(draft.tenantId()),
                draft.name(),
                normalizePlatform(draft.platformType()),
                adapterPluginId,
                draft.baseUrl(),
                draft.authType(),
                draft.defaultHeaders(),
                draft.authConfig(),
                draft.enabled(),
                draft.description(),
                draft.tags(),
                existing == null ? now : existing.createdAt(),
                now,
                existing == null ? Instant.EPOCH : existing.lastSyncAt()
        );
        platformConnectionStore.upsert(saved);
        return saved;
    }

    public Optional<PlatformSyncResult> syncPlatformConnection(String connectionId) {
        Optional<PlatformConnection> existing = platformConnectionStore.findById(connectionId);
        if (existing.isEmpty()) {
            return Optional.empty();
        }
        PlatformConnection current = existing.get();
        Instant syncedAt = Instant.now();

        String syncMode = "timestamp-only";
        int configuredApps = 0;
        int syncedAgents = 0;
        int skippedApps = 0;
        int failedApps = 0;
        int prunedAgents = 0;
        List<Map<String, Object>> appResults = List.of();

        if (properties.getControl().getDifySync().isEnabled()
                && "dify".equalsIgnoreCase(normalizePlatform(current.platformType()))) {
            DifyCatalogSyncOutcome outcome = null;
            if (hasWorkspaceCatalogConfig(current.authConfig())) {
                outcome = syncDifyWorkspaceCatalog(current, syncedAt);
                syncMode = "dify-workspace-postgres";
            } else if (hasServiceCatalogApps(current.authConfig())) {
                outcome = syncDifyServiceCatalog(current, syncedAt);
                syncMode = "dify-service-api";
            }
            if (outcome != null) {
                configuredApps = outcome.configuredApps();
                syncedAgents = outcome.syncedAgents();
                skippedApps = outcome.skippedApps();
                failedApps = outcome.failedApps();
                prunedAgents = outcome.prunedAgents();
                appResults = outcome.appResults();
            }
        }

        Map<String, Object> authConfig = new LinkedHashMap<>(current.authConfig());
        authConfig.put("lastSyncSummary", Map.of(
                "syncMode", syncMode,
                "configuredApps", configuredApps,
                "syncedAgents", syncedAgents,
                "skippedApps", skippedApps,
                "failedApps", failedApps,
                "prunedAgents", prunedAgents,
                "syncedAt", syncedAt.toString()
        ));

        PlatformConnection synced = new PlatformConnection(
                current.connectionId(),
                current.tenantId(),
                current.name(),
                current.platformType(),
                current.adapterPluginId(),
                current.baseUrl(),
                current.authType(),
                current.defaultHeaders(),
                authConfig,
                current.enabled(),
                current.description(),
                current.tags(),
                current.createdAt(),
                syncedAt,
                syncedAt
        );
        platformConnectionStore.upsert(synced);
        return Optional.of(new PlatformSyncResult(
                synced,
                syncMode,
                configuredApps,
                syncedAgents,
                skippedApps,
                failedApps,
                prunedAgents,
                appResults,
                syncedAt
        ));
    }

    public boolean deletePlatformConnection(String connectionId) {
        for (AgentRegistration agent : agentRegistrationStore.findByConnectionId(connectionId)) {
            agentRegistrationStore.delete(agent.agentId());
            deleteTasksByAgent(agent.agentId());
        }
        return platformConnectionStore.delete(connectionId);
    }

    private boolean hasWorkspaceCatalogConfig(Map<String, Object> authConfig) {
        Map<String, Object> workspaceCatalog = asObjectMap(authConfig.get("workspaceCatalog"));
        if (workspaceCatalog.isEmpty()) {
            return false;
        }
        boolean enabled = !workspaceCatalog.containsKey("enabled") || asBoolean(workspaceCatalog.get("enabled"));
        if (!enabled) {
            return false;
        }
        String jdbcUrl = firstNonBlank(
                stringValue(workspaceCatalog.get("jdbcUrl")),
                stringValue(asObjectMap(workspaceCatalog.get("postgres")).get("jdbcUrl"))
        );
        return jdbcUrl != null && !jdbcUrl.isBlank();
    }

    @SuppressWarnings("unchecked")
    private boolean hasServiceCatalogApps(Map<String, Object> authConfig) {
        Map<String, Object> serviceCatalog = authConfig.get("serviceCatalog") instanceof Map<?, ?> map
                ? (Map<String, Object>) map
                : authConfig;
        return !listOfMaps(serviceCatalog.get("apps")).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private DifyCatalogSyncOutcome syncDifyServiceCatalog(PlatformConnection connection, Instant syncedAt) {
        Map<String, Object> authConfig = connection.authConfig();
        Map<String, Object> serviceCatalog = authConfig.get("serviceCatalog") instanceof Map<?, ?> map
                ? (Map<String, Object>) map
                : authConfig;
        List<Map<String, Object>> apps = listOfMaps(serviceCatalog.get("apps"));
        int maxApps = Math.max(1, properties.getControl().getDifySync().getMaxAppsPerSync());
        if (apps.size() > maxApps) {
            apps = apps.subList(0, maxApps);
        }
        if (apps.isEmpty()) {
            throw new IllegalArgumentException("dify service catalog sync requires authConfig.serviceCatalog.apps");
        }

        boolean pruneMissingAgents = asBoolean(serviceCatalog.get("pruneMissingAgents"));
        List<Map<String, Object>> appResults = new ArrayList<>();
        Set<String> syncedExternalIds = new HashSet<>();

        int syncedAgents = 0;
        int skippedApps = 0;
        int failedApps = 0;

        int index = 0;
        for (Map<String, Object> app : apps) {
            index += 1;
            boolean enabled = !app.containsKey("enabled") || asBoolean(app.get("enabled"));
            if (!enabled) {
                skippedApps += 1;
                appResults.add(Map.of(
                        "index", index,
                        "status", "SKIPPED",
                        "reason", "disabled"
                ));
                continue;
            }

            String apiKey = firstNonBlank(
                    stringValue(app.get("apiKey")),
                    stringValue(app.get("appApiKey")),
                    stringValue(app.get("token"))
            );
            if (apiKey == null || apiKey.isBlank()) {
                failedApps += 1;
                appResults.add(Map.of(
                        "index", index,
                        "status", "FAILED",
                        "reason", "missing api key"
                ));
                continue;
            }

            try {
                Map<String, Object> parameters = difyServiceCatalogSyncService.fetchParameters(
                        connection.baseUrl(),
                        apiKey,
                        connection.defaultHeaders()
                );
                AgentRegistration syncedAgent = toSyncedDifyAgent(connection, app, parameters, index, syncedAt);
                agentRegistrationStore.upsert(syncedAgent);
                syncedExternalIds.add(syncedAgent.externalAgentId());
                syncedAgents += 1;

                appResults.add(Map.of(
                        "index", index,
                        "status", "SYNCED",
                        "agentId", syncedAgent.agentId(),
                        "externalAgentId", syncedAgent.externalAgentId(),
                        "agentName", syncedAgent.agentName(),
                        "runtimeType", syncedAgent.runtimeType()
                ));
            } catch (Exception exception) {
                failedApps += 1;
                appResults.add(Map.of(
                        "index", index,
                        "status", "FAILED",
                        "reason", exception.getMessage() == null ? "sync failed" : exception.getMessage()
                ));
            }
        }

        int prunedAgents = 0;
        if (pruneMissingAgents) {
            Collection<AgentRegistration> existingAgents = agentRegistrationStore.findByConnectionId(connection.connectionId());
            for (AgentRegistration agent : existingAgents) {
                if (!isDifyManagedAgent(agent)) {
                    continue;
                }
                if (syncedExternalIds.contains(agent.externalAgentId())) {
                    continue;
                }
                if (agentRegistrationStore.delete(agent.agentId())) {
                    deleteTasksByAgent(agent.agentId());
                    prunedAgents += 1;
                }
            }
        }

        String traceId = UUID.randomUUID().toString();
        auditEventStore.append(AuditEvent.of(traceId, AuditEventType.CONTROL_SYNC, "control-center", Map.of(
                "tenantId", connection.tenantId(),
                "connectionId", connection.connectionId(),
                "platformType", connection.platformType(),
                "syncMode", "dify-service-api",
                "configuredApps", apps.size(),
                "syncedAgents", syncedAgents,
                "skippedApps", skippedApps,
                "failedApps", failedApps,
                "prunedAgents", prunedAgents
        )));

        return new DifyCatalogSyncOutcome(
                apps.size(),
                syncedAgents,
                skippedApps,
                failedApps,
                prunedAgents,
                appResults
        );
    }

    private DifyCatalogSyncOutcome syncDifyWorkspaceCatalog(PlatformConnection connection, Instant syncedAt) {
        Map<String, Object> authConfig = connection.authConfig();
        Map<String, Object> workspaceCatalog = asObjectMap(authConfig.get("workspaceCatalog"));
        if (workspaceCatalog.isEmpty()) {
            throw new IllegalArgumentException("dify workspace sync requires authConfig.workspaceCatalog");
        }

        boolean includeDisabledApps = !workspaceCatalog.containsKey("includeDisabledApps")
                || asBoolean(workspaceCatalog.get("includeDisabledApps"));
        boolean requireEnableApi = asBoolean(workspaceCatalog.get("requireEnableApi"));
        boolean pruneMissingAgents = asBoolean(workspaceCatalog.get("pruneMissingAgents"));

        DifyWorkspaceCatalogSyncService.WorkspaceCatalogSnapshot snapshot =
                difyWorkspaceCatalogSyncService.fetchWorkspaceCatalog(workspaceCatalog);

        List<Map<String, Object>> appResults = new ArrayList<>();
        Set<String> syncedExternalIds = new HashSet<>();
        int syncedAgents = 0;
        int skippedApps = 0;
        int failedApps = 0;
        int index = 0;

        for (DifyWorkspaceCatalogSyncService.WorkspaceAppRecord app : snapshot.apps()) {
            index += 1;
            if (!includeDisabledApps && !"normal".equalsIgnoreCase(firstNonBlank(app.appStatus(), "normal"))) {
                skippedApps += 1;
                appResults.add(Map.of(
                        "index", index,
                        "status", "SKIPPED",
                        "appId", app.appId(),
                        "appMode", firstNonBlank(app.appMode(), "unknown"),
                        "reason", "app status is not normal"
                ));
                continue;
            }
            if (requireEnableApi && !app.enableApi()) {
                skippedApps += 1;
                appResults.add(Map.of(
                        "index", index,
                        "status", "SKIPPED",
                        "appId", app.appId(),
                        "appMode", firstNonBlank(app.appMode(), "unknown"),
                        "reason", "enable_api is false"
                ));
                continue;
            }

            try {
                AgentRegistration syncedAgent = toWorkspaceSyncedDifyAgent(connection, app, syncedAt);
                agentRegistrationStore.upsert(syncedAgent);
                syncedExternalIds.add(syncedAgent.externalAgentId());
                syncedAgents += 1;
                appResults.add(Map.of(
                        "index", index,
                        "status", "SYNCED",
                        "appId", app.appId(),
                        "appMode", firstNonBlank(app.appMode(), "unknown"),
                        "agentId", syncedAgent.agentId(),
                        "externalAgentId", syncedAgent.externalAgentId(),
                        "agentName", syncedAgent.agentName(),
                        "runtimeType", syncedAgent.runtimeType()
                ));
            } catch (Exception exception) {
                failedApps += 1;
                appResults.add(Map.of(
                        "index", index,
                        "status", "FAILED",
                        "appId", firstNonBlank(app.appId(), "unknown"),
                        "appMode", firstNonBlank(app.appMode(), "unknown"),
                        "reason", firstNonBlank(exception.getMessage(), "sync failed")
                ));
            }
        }

        int prunedAgents = 0;
        if (pruneMissingAgents) {
            Collection<AgentRegistration> existingAgents = agentRegistrationStore.findByConnectionId(connection.connectionId());
            for (AgentRegistration agent : existingAgents) {
                if (!isDifyManagedAgent(agent)) {
                    continue;
                }
                if (syncedExternalIds.contains(agent.externalAgentId())) {
                    continue;
                }
                if (agentRegistrationStore.delete(agent.agentId())) {
                    deleteTasksByAgent(agent.agentId());
                    prunedAgents += 1;
                }
            }
        }

        String traceId = UUID.randomUUID().toString();
        Map<String, Object> auditPayload = new LinkedHashMap<>();
        auditPayload.put("tenantId", connection.tenantId());
        auditPayload.put("connectionId", connection.connectionId());
        auditPayload.put("platformType", connection.platformType());
        auditPayload.put("syncMode", "dify-workspace-postgres");
        auditPayload.put("configuredApps", snapshot.apps().size());
        auditPayload.put("syncedAgents", syncedAgents);
        auditPayload.put("skippedApps", skippedApps);
        auditPayload.put("failedApps", failedApps);
        auditPayload.put("prunedAgents", prunedAgents);
        auditPayload.put("tenantFilter", snapshot.tenantIdFilter());
        auditEventStore.append(AuditEvent.of(traceId, AuditEventType.CONTROL_SYNC, "control-center", auditPayload));

        return new DifyCatalogSyncOutcome(
                snapshot.apps().size(),
                syncedAgents,
                skippedApps,
                failedApps,
                prunedAgents,
                appResults
        );
    }

    private AgentRegistration toWorkspaceSyncedDifyAgent(PlatformConnection connection,
                                                          DifyWorkspaceCatalogSyncService.WorkspaceAppRecord app,
                                                          Instant syncedAt) {
        String appType = normalizeDifyAppType(app.appMode());
        String externalAgentId = firstNonBlank(app.appId(), "dify-app");
        String candidateAgentId = "dify-" + connection.connectionId() + "-" + slugifyId(externalAgentId);
        String agentId = shortenId(candidateAgentId);
        String agentName = firstNonBlank(app.appName(), externalAgentId);
        String runtimeType = resolveRuntimeType(appType);

        AgentRegistration existing = agentRegistrationStore.findById(agentId).orElse(null);
        Map<String, String> labels = new LinkedHashMap<>();
        if (existing != null) {
            labels.putAll(existing.labels());
        }
        labels.put("platform", "dify");
        labels.put("appType", appType);
        labels.put("syncSource", "workspace-postgres");
        if (app.tenantId() != null && !app.tenantId().isBlank()) {
            labels.put("difyTenantId", app.tenantId());
        }
        if (app.tenantName() != null && !app.tenantName().isBlank()) {
            labels.put("difyTenantName", app.tenantName());
        }

        Map<String, Object> metadata = new LinkedHashMap<>();
        if (existing != null) {
            metadata.putAll(existing.metadata());
        }
        metadata.put("managedBy", "dify-workspace-sync");
        metadata.put("connectionId", connection.connectionId());
        metadata.put("platformType", "dify");
        metadata.put("difyAppType", appType);
        metadata.put("difyWorkspaceCatalog", buildWorkspaceCatalogMetadata(connection, app, syncedAt));

        Instant now = Instant.now();
        return new AgentRegistration(
                agentId,
                normalizeTenant(connection.tenantId()),
                connection.connectionId(),
                externalAgentId,
                agentName,
                runtimeType,
                "normal".equalsIgnoreCase(firstNonBlank(app.appStatus(), "normal")),
                labels,
                metadata,
                existing == null ? now : existing.createdAt(),
                now,
                now
        );
    }

    private Map<String, Object> buildWorkspaceCatalogMetadata(PlatformConnection connection,
                                                              DifyWorkspaceCatalogSyncService.WorkspaceAppRecord app,
                                                              Instant syncedAt) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("source", "postgres");
        metadata.put("baseUrl", connection.baseUrl());
        metadata.put("syncedAt", syncedAt.toString());
        metadata.put("appStatus", firstNonBlank(app.appStatus(), "unknown"));
        metadata.put("enableApi", app.enableApi());
        metadata.put("enableSite", app.enableSite());
        metadata.put("description", firstNonBlank(app.description(), ""));
        if (app.createdAt() != null) {
            metadata.put("createdAt", app.createdAt().toString());
        }
        if (app.updatedAt() != null) {
            metadata.put("updatedAt", app.updatedAt().toString());
        }
        if (app.tenantId() != null && !app.tenantId().isBlank()) {
            metadata.put("tenantId", app.tenantId());
        }
        if (app.tenantName() != null && !app.tenantName().isBlank()) {
            metadata.put("tenantName", app.tenantName());
        }

        if (app.apiTokenSummary() != null) {
            Map<String, Object> token = new LinkedHashMap<>();
            token.put("tokenPrefix", firstNonBlank(app.apiTokenSummary().tokenPrefix(), ""));
            if (app.apiTokenSummary().createdAt() != null) {
                token.put("createdAt", app.apiTokenSummary().createdAt().toString());
            }
            if (app.apiTokenSummary().lastUsedAt() != null) {
                token.put("lastUsedAt", app.apiTokenSummary().lastUsedAt().toString());
            }
            metadata.put("apiToken", token);
        }

        if (app.workflowSummary() != null) {
            Map<String, Object> workflow = new LinkedHashMap<>();
            workflow.put("workflowType", firstNonBlank(app.workflowSummary().workflowType(), ""));
            workflow.put("workflowVersion", firstNonBlank(app.workflowSummary().workflowVersion(), ""));
            workflow.put("nodeCount", app.workflowSummary().nodeCount());
            workflow.put("nodeTypes", app.workflowSummary().nodeTypes());
            workflow.put("featureSnapshot", app.workflowSummary().featureSnapshot());
            if (app.workflowSummary().updatedAt() != null) {
                workflow.put("updatedAt", app.workflowSummary().updatedAt().toString());
            }
            metadata.put("workflow", workflow);
        }

        if (app.triggerSummary() != null) {
            Map<String, Object> trigger = new LinkedHashMap<>();
            trigger.put("triggerCount", app.triggerSummary().triggerCount());
            if (app.triggerSummary().updatedAt() != null) {
                trigger.put("updatedAt", app.triggerSummary().updatedAt().toString());
            }
            metadata.put("triggers", trigger);
        }

        List<Map<String, Object>> mcpServers = new ArrayList<>();
        for (DifyWorkspaceCatalogSyncService.McpServerSummary server : app.mcpServers()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", firstNonBlank(server.name(), ""));
            row.put("description", firstNonBlank(server.description(), ""));
            row.put("serverCode", firstNonBlank(server.serverCode(), ""));
            row.put("status", firstNonBlank(server.status(), ""));
            row.put("parameters", server.parameters());
            if (server.updatedAt() != null) {
                row.put("updatedAt", server.updatedAt().toString());
            }
            mcpServers.add(row);
        }
        metadata.put("mcpServers", mcpServers);
        return metadata;
    }

    @SuppressWarnings("unchecked")
    private AgentRegistration toSyncedDifyAgent(PlatformConnection connection,
                                                Map<String, Object> app,
                                                Map<String, Object> parameters,
                                                int index,
                                                Instant syncedAt) {
        String appType = normalizeDifyAppType(firstNonBlank(
                stringValue(app.get("appType")),
                stringValue(app.get("mode")),
                stringValue(app.get("appMode"))
        ));
        String externalAgentId = firstNonBlank(
                stringValue(app.get("externalAgentId")),
                stringValue(app.get("appId")),
                stringValue(parameters.get("app_id")),
                stringValue(parameters.get("appId"))
        );
        if (externalAgentId == null || externalAgentId.isBlank()) {
            externalAgentId = "dify-app-" + index;
        }

        String candidateAgentId = firstNonBlank(
                stringValue(app.get("agentId")),
                "dify-" + connection.connectionId() + "-" + slugifyId(externalAgentId)
        );
        String agentId = shortenId(candidateAgentId);

        String agentName = firstNonBlank(
                stringValue(app.get("agentName")),
                stringValue(app.get("name")),
                stringValue(parameters.get("app_name")),
                stringValue(parameters.get("name")),
                externalAgentId
        );
        String runtimeType = firstNonBlank(
                stringValue(app.get("runtimeType")),
                resolveRuntimeType(appType)
        );
        boolean enabled = !app.containsKey("enabled") || asBoolean(app.get("enabled"));

        AgentRegistration existing = agentRegistrationStore.findById(agentId).orElse(null);
        Map<String, String> labels = new LinkedHashMap<>();
        if (existing != null) {
            labels.putAll(existing.labels());
        }
        labels.put("platform", "dify");
        labels.put("appType", appType);
        labels.put("syncSource", "service-api");
        labels.putAll(asStringMap(app.get("labels")));

        Map<String, Object> metadata = new LinkedHashMap<>();
        if (existing != null) {
            metadata.putAll(existing.metadata());
        }
        metadata.putAll(asObjectMap(app.get("metadata")));
        metadata.put("managedBy", "dify-service-api-sync");
        metadata.put("connectionId", connection.connectionId());
        metadata.put("platformType", "dify");
        metadata.put("difyAppType", appType);
        metadata.put("difyServiceApi", Map.of(
                "baseUrl", connection.baseUrl(),
                "path", "/v1/parameters",
                "syncedAt", syncedAt.toString(),
                "parameters", compactDifyParameters(parameters)
        ));

        Instant now = Instant.now();
        return new AgentRegistration(
                agentId,
                normalizeTenant(connection.tenantId()),
                connection.connectionId(),
                externalAgentId,
                agentName,
                runtimeType,
                enabled,
                labels,
                metadata,
                existing == null ? now : existing.createdAt(),
                now,
                now
        );
    }

    private Map<String, Object> compactDifyParameters(Map<String, Object> parameters) {
        if (parameters == null || parameters.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> compact = new LinkedHashMap<>();
        copyIfPresent(compact, parameters, "app_name");
        copyIfPresent(compact, parameters, "opening_statement");
        copyIfPresent(compact, parameters, "suggested_questions");
        copyIfPresent(compact, parameters, "user_input_form");
        copyIfPresent(compact, parameters, "file_upload");
        copyIfPresent(compact, parameters, "speech_to_text");
        copyIfPresent(compact, parameters, "retriever_resource");
        copyIfPresent(compact, parameters, "annotation_reply");
        compact.put("parameterKeys", new ArrayList<>(parameters.keySet()));
        if (compact.size() <= 1) {
            compact.putAll(parameters);
        }
        return compact;
    }

    private void copyIfPresent(Map<String, Object> target, Map<String, Object> source, String key) {
        if (source.containsKey(key)) {
            target.put(key, source.get(key));
        }
    }

    private boolean isDifyManagedAgent(AgentRegistration agent) {
        if (agent == null) {
            return false;
        }
        Object managedBy = agent.metadata().get("managedBy");
        if (managedBy == null) {
            return false;
        }
        String value = String.valueOf(managedBy).trim().toLowerCase(Locale.ROOT);
        return "dify-service-api-sync".equals(value) || "dify-workspace-sync".equals(value);
    }

    private String resolveRuntimeType(String appType) {
        return switch (normalizeDifyAppType(appType)) {
            case "workflow" -> "dify-workflow";
            case "completion", "text-generation" -> "dify-completion";
            case "agent" -> "dify-agent";
            default -> "dify-chat";
        };
    }

    private String normalizeDifyAppType(String appType) {
        if (appType == null || appType.isBlank()) {
            return "chat";
        }
        String normalized = appType.trim().toLowerCase(Locale.ROOT);
        if ("advanced-chat".equals(normalized) || "chatbot".equals(normalized) || "chat".equals(normalized)) {
            return "chat";
        }
        return normalized;
    }

    private String slugifyId(String value) {
        if (value == null || value.isBlank()) {
            return "app";
        }
        StringBuilder builder = new StringBuilder();
        for (char ch : value.toLowerCase(Locale.ROOT).toCharArray()) {
            if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9') || ch == '-' || ch == '_' || ch == '.') {
                builder.append(ch);
            } else {
                builder.append('-');
            }
        }
        String result = builder.toString();
        while (result.contains("--")) {
            result = result.replace("--", "-");
        }
        result = result.replaceAll("^-+", "").replaceAll("-+$", "");
        return result.isBlank() ? "app" : result;
    }

    private String shortenId(String id) {
        if (id == null || id.isBlank()) {
            return UUID.randomUUID().toString();
        }
        if (id.length() <= 120) {
            return id;
        }
        String hash = Integer.toHexString(id.hashCode());
        return id.substring(0, 110) + "-" + hash;
    }

    public Collection<AgentRegistration> listAgents(String tenantId, String connectionId) {
        String resolvedTenant = normalizeTenant(tenantId);
        Collection<AgentRegistration> tenantAgents = agentRegistrationStore.findByTenant(resolvedTenant);
        if (connectionId == null || connectionId.isBlank()) {
            return tenantAgents.stream().sorted(Comparator.comparing(AgentRegistration::updatedAt).reversed()).toList();
        }
        return tenantAgents.stream()
                .filter(agent -> connectionId.equalsIgnoreCase(agent.connectionId()))
                .sorted(Comparator.comparing(AgentRegistration::updatedAt).reversed())
                .toList();
    }

    public Optional<AgentRegistration> getAgent(String agentId) {
        return agentRegistrationStore.findById(agentId);
    }

    public AgentRegistration upsertAgent(AgentRegistration draft) {
        if (!draft.connectionId().isBlank() && platformConnectionStore.findById(draft.connectionId()).isEmpty()) {
            throw new IllegalArgumentException("platform connection not found: " + draft.connectionId());
        }

        Instant now = Instant.now();
        AgentRegistration existing = agentRegistrationStore.findById(draft.agentId()).orElse(null);
        AgentRegistration saved = new AgentRegistration(
                draft.agentId(),
                normalizeTenant(draft.tenantId()),
                draft.connectionId(),
                draft.externalAgentId(),
                draft.agentName(),
                draft.runtimeType(),
                draft.enabled(),
                draft.labels(),
                draft.metadata(),
                existing == null ? now : existing.createdAt(),
                now,
                existing == null ? Instant.EPOCH : existing.lastSeenAt()
        );
        agentRegistrationStore.upsert(saved);
        return saved;
    }

    public boolean deleteAgent(String agentId) {
        deleteTasksByAgent(agentId);
        return agentRegistrationStore.delete(agentId);
    }

    public ScanReport scanAgentStatic(String agentId) {
        AgentRegistration agent = agentRegistrationStore.findById(agentId)
                .orElseThrow(() -> new IllegalArgumentException("agent not found: " + agentId));
        PlatformConnection connection = platformConnectionStore.findById(agent.connectionId())
                .orElseThrow(() -> new IllegalArgumentException("platform connection not found: " + agent.connectionId()));

        String appId = agent.externalAgentId().isBlank() ? agent.agentId() : agent.externalAgentId();
        UniversalStaticScanRequest request = new UniversalStaticScanRequest(
                agent.tenantId(),
                connection.platformType(),
                appId,
                stringValue(agent.metadata().get("systemPrompt")),
                stringValue(agent.metadata().get("developerPrompt")),
                listOfStrings(agent.metadata().get("promptTemplates")),
                listOfTools(agent.metadata().get("tools")),
                listOfSkills(agent.metadata().get("skills")),
                listOfRoutes(agent.metadata().get("a2aRoutes")),
                listOfMcpTools(agent.metadata().get("mcpTools")),
                listOfStrings(agent.metadata().get("knowledgeSamples")),
                buildStaticScanMetadata(connection, agent)
        );
        return universalPlatformScanService.scanStatic(request);
    }

    public Collection<McpScanTask> listMcpTasks(String tenantId, String agentId) {
        String resolvedTenant = normalizeTenant(tenantId);
        Collection<McpScanTask> tasks = mcpScanTaskStore.findByTenant(resolvedTenant);
        if (agentId == null || agentId.isBlank()) {
            return tasks.stream().sorted(Comparator.comparing(McpScanTask::updatedAt).reversed()).toList();
        }
        return tasks.stream()
                .filter(task -> agentId.equalsIgnoreCase(task.agentId()))
                .sorted(Comparator.comparing(McpScanTask::updatedAt).reversed())
                .toList();
    }

    public Optional<McpScanTask> getMcpTask(String taskId) {
        return mcpScanTaskStore.findById(taskId);
    }

    public McpScanTask upsertMcpTask(McpScanTask draft) {
        validateTaskTarget(draft);
        Instant now = Instant.now();
        McpScanTask existing = mcpScanTaskStore.findById(draft.taskId()).orElse(null);

        McpScanTask saved = new McpScanTask(
                draft.taskId(),
                normalizeTenant(draft.tenantId()),
                draft.name(),
                draft.connectionId(),
                draft.agentId(),
                draft.mode(),
                draft.enabled(),
                draft.intervalSeconds(),
                draft.riskThreshold(),
                draft.autoRemediation(),
                draft.description(),
                draft.tags(),
                draft.schemaTools(),
                draft.runtimeProbes(),
                existing == null ? Instant.now() : existing.nextRunAt(),
                existing == null ? Instant.EPOCH : existing.lastRunAt(),
                existing == null ? "" : existing.lastRunId(),
                existing == null ? now : existing.createdAt(),
                now
        );
        mcpScanTaskStore.upsert(saved);
        return saved;
    }

    public Optional<McpScanTask> setTaskEnabled(String taskId, boolean enabled) {
        Optional<McpScanTask> optional = mcpScanTaskStore.findById(taskId);
        if (optional.isEmpty()) {
            return Optional.empty();
        }
        McpScanTask current = optional.get();
        Instant now = Instant.now();
        McpScanTask updated = new McpScanTask(
                current.taskId(),
                current.tenantId(),
                current.name(),
                current.connectionId(),
                current.agentId(),
                current.mode(),
                enabled,
                current.intervalSeconds(),
                current.riskThreshold(),
                current.autoRemediation(),
                current.description(),
                current.tags(),
                current.schemaTools(),
                current.runtimeProbes(),
                now.plusSeconds(current.intervalSeconds()),
                current.lastRunAt(),
                current.lastRunId(),
                current.createdAt(),
                now
        );
        mcpScanTaskStore.upsert(updated);
        return Optional.of(updated);
    }

    public boolean deleteMcpTask(String taskId) {
        return mcpScanTaskStore.delete(taskId);
    }

    public Collection<McpScanTaskRun> listTaskRuns(String taskId, int limit) {
        return mcpScanTaskRunStore.findByTaskId(taskId, Math.max(1, limit));
    }

    public Collection<McpScanTaskRun> listRecentRunsByTenant(String tenantId, int limit) {
        return mcpScanTaskRunStore.findByTenant(normalizeTenant(tenantId), Math.max(1, limit));
    }

    public Optional<McpScanTaskRun> runMcpTaskNow(String taskId, String triggeredBy, TraceContext fallbackTraceContext) {
        Optional<McpScanTask> optional = mcpScanTaskStore.findById(taskId);
        if (optional.isEmpty()) {
            return Optional.empty();
        }

        McpScanTask task = optional.get();
        Instant startedAt = Instant.now();
        String runId = UUID.randomUUID().toString();
        TraceContext traceContext = TraceContext.builder()
                .traceId(fallbackTraceContext == null ? UUID.randomUUID().toString() : fallbackTraceContext.traceId())
                .tenantId(task.tenantId())
                .agentId(task.agentId().isBlank() ? "control-center" : task.agentId())
                .sessionId("control-mcp-task")
                .userId(triggeredBy == null || triggeredBy.isBlank() ? "system" : triggeredBy)
                .tag("taskId", task.taskId())
                .tag("taskRunId", runId)
                .build();

        try {
            List<McpScanResponse> responses = executeTask(task, traceContext);
            ScanReport report = buildTaskScanReport(task, runId, responses, startedAt);
            scanReportStore.save(report);

            McpScanTaskRunStatus runStatus = report.status() == ScanStatus.FAILED
                    ? McpScanTaskRunStatus.FAILED
                    : report.status() == ScanStatus.PARTIAL ? McpScanTaskRunStatus.PARTIAL : McpScanTaskRunStatus.SUCCESS;
            String mergedDecision = mergedDecision(responses);

            McpScanTaskRun run = new McpScanTaskRun(
                    runId,
                    task.taskId(),
                    task.tenantId(),
                    triggeredBy,
                    runStatus,
                    mergedDecision,
                    report.totalRiskScore(),
                    report.findingCount(),
                    report.reportId(),
                    runStatus == McpScanTaskRunStatus.FAILED ? "task failed" : "task executed",
                    Map.of("scanTypes", responses.stream().map(McpScanResponse::scanType).toList()),
                    startedAt,
                    Instant.now()
            );

            mcpScanTaskRunStore.append(
                    run,
                    Math.max(1, properties.getControl().getTaskRunHistoryLimit()),
                    Math.max(1, properties.getControl().getTenantRunHistoryLimit())
            );
            mcpScanTaskStore.upsert(withTaskRunResult(task, run));
            return Optional.of(run);
        } catch (Exception exception) {
            McpScanTaskRun failed = new McpScanTaskRun(
                    runId,
                    task.taskId(),
                    task.tenantId(),
                    triggeredBy,
                    McpScanTaskRunStatus.FAILED,
                    "BLOCK",
                    100,
                    1,
                    "",
                    "task execution failed",
                    Map.of("error", exception.getClass().getSimpleName()),
                    startedAt,
                    Instant.now()
            );
            mcpScanTaskRunStore.append(
                    failed,
                    Math.max(1, properties.getControl().getTaskRunHistoryLimit()),
                    Math.max(1, properties.getControl().getTenantRunHistoryLimit())
            );
            mcpScanTaskStore.upsert(withTaskRunResult(task, failed));
            return Optional.of(failed);
        }
    }

    public List<McpScanTaskRun> runDueTasks(Instant now, int batchSize) {
        if (!properties.getControl().isEnabled()) {
            return List.of();
        }
        Instant checkpoint = now == null ? Instant.now() : now;
        int safeBatchSize = Math.max(1, batchSize);

        List<McpScanTask> dueTasks = mcpScanTaskStore.findEnabled().stream()
                .filter(task -> !task.nextRunAt().isAfter(checkpoint))
                .sorted(Comparator.comparing(McpScanTask::nextRunAt))
                .limit(safeBatchSize)
                .toList();

        List<McpScanTaskRun> runs = new ArrayList<>();
        for (McpScanTask task : dueTasks) {
            runMcpTaskNow(task.taskId(), "scheduler", TraceContext.builder().tenantId(task.tenantId()).agentId("control-center").build())
                    .ifPresent(runs::add);
        }
        return runs;
    }

    private List<McpScanResponse> executeTask(McpScanTask task, TraceContext traceContext) {
        List<McpScanResponse> responses = new ArrayList<>();
        if (includesSchema(task.mode())) {
            List<McpToolDescriptor> tools = resolveSchemaTools(task);
            if (!tools.isEmpty()) {
                responses.add(mcpSecurityScannerService.scanSchema(tools, traceContext));
            }
        }
        if (includesRuntime(task.mode())) {
            List<McpRuntimeProbe> probes = resolveRuntimeProbes(task);
            for (McpRuntimeProbe probe : probes) {
                responses.add(mcpSecurityScannerService.scanRuntime(
                        probe.serverName(),
                        probe.toolName(),
                        probe.sampleRequest(),
                        probe.sampleResponse(),
                        traceContext
                ));
            }
        }
        if (responses.isEmpty()) {
            throw new IllegalArgumentException("task has no mcp scan targets configured");
        }
        return responses;
    }

    private ScanReport buildTaskScanReport(McpScanTask task,
                                           String runId,
                                           List<McpScanResponse> responses,
                                           Instant startedAt) {
        List<ScanFinding> findings = new ArrayList<>();
        int maxRisk = 0;
        for (McpScanResponse response : responses) {
            maxRisk = Math.max(maxRisk, response.totalRiskScore());
            for (McpRiskFinding finding : response.findings()) {
                findings.add(new ScanFinding(
                        UUID.randomUUID().toString(),
                        ScanTargetType.MCP,
                        task.agentId().isBlank() ? task.taskId() : task.agentId(),
                        finding.riskLevel(),
                        finding.riskScore(),
                        "MCP " + response.scanType() + " 命中: " + finding.type(),
                        finding.message(),
                        Map.of("evidence", finding.evidence(), "taskId", task.taskId(), "scanType", response.scanType())
                ));
            }
        }

        String decision = mergedDecision(responses);
        ScanStatus status = "BLOCK".equalsIgnoreCase(decision)
                ? ScanStatus.PARTIAL
                : maxRisk >= Math.max(1, task.riskThreshold()) ? ScanStatus.PARTIAL : ScanStatus.SUCCESS;
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("taskId", task.taskId());
        summary.put("taskName", task.name());
        summary.put("mode", task.mode().name());
        summary.put("decision", decision);
        summary.put("responseCount", responses.size());
        summary.put("riskThreshold", task.riskThreshold());
        summary.put("scanTypes", responses.stream().map(McpScanResponse::scanType).toList());

        return new ScanReport(
                null,
                task.tenantId(),
                startedAt,
                Instant.now(),
                status,
                maxRisk,
                findings.size(),
                findings,
                summary,
                Map.of(
                        "source", "control-center-mcp-task",
                        "taskId", task.taskId(),
                        "runId", runId,
                        "autoRemediation", task.autoRemediation()
                )
        );
    }

    private McpScanTask withTaskRunResult(McpScanTask task, McpScanTaskRun run) {
        return new McpScanTask(
                task.taskId(),
                task.tenantId(),
                task.name(),
                task.connectionId(),
                task.agentId(),
                task.mode(),
                task.enabled(),
                task.intervalSeconds(),
                task.riskThreshold(),
                task.autoRemediation(),
                task.description(),
                task.tags(),
                task.schemaTools(),
                task.runtimeProbes(),
                run.finishedAt().plusSeconds(task.intervalSeconds()),
                run.finishedAt(),
                run.runId(),
                task.createdAt(),
                run.finishedAt()
        );
    }

    private String mergedDecision(List<McpScanResponse> responses) {
        String decision = "ALLOW";
        for (McpScanResponse response : responses) {
            if (severity(response.decision()) > severity(decision)) {
                decision = response.decision();
            }
        }
        return decision;
    }

    private int severity(String decision) {
        String normalized = decision == null ? "" : decision.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "BLOCK" -> 4;
            case "ASK_USER" -> 3;
            case "MASK" -> 2;
            case "DEFER" -> 1;
            default -> 0;
        };
    }

    private void deleteTasksByAgent(String agentId) {
        List<McpScanTask> tasks = mcpScanTaskStore.findAll().stream()
                .filter(task -> agentId.equalsIgnoreCase(task.agentId()))
                .toList();
        for (McpScanTask task : tasks) {
            mcpScanTaskStore.delete(task.taskId());
        }
    }

    private void validateTaskTarget(McpScanTask task) {
        if (!task.connectionId().isBlank() && platformConnectionStore.findById(task.connectionId()).isEmpty()) {
            throw new IllegalArgumentException("platform connection not found: " + task.connectionId());
        }
        if (!task.agentId().isBlank() && agentRegistrationStore.findById(task.agentId()).isEmpty()) {
            throw new IllegalArgumentException("agent not found: " + task.agentId());
        }
        if (includesSchema(task.mode()) && task.schemaTools().isEmpty() && task.agentId().isBlank()) {
            throw new IllegalArgumentException("schema task requires schemaTools or agent-bound mcpTools");
        }
        if (includesRuntime(task.mode()) && task.runtimeProbes().isEmpty() && task.agentId().isBlank()) {
            throw new IllegalArgumentException("runtime task requires runtimeProbes or agent-bound probes");
        }
    }

    private List<McpToolDescriptor> resolveSchemaTools(McpScanTask task) {
        if (!task.schemaTools().isEmpty()) {
            return task.schemaTools();
        }
        if (task.agentId().isBlank()) {
            return List.of();
        }
        return agentRegistrationStore.findById(task.agentId())
                .map(agent -> listOfMcpTools(agent.metadata().get("mcpTools")))
                .orElse(List.of());
    }

    private List<McpRuntimeProbe> resolveRuntimeProbes(McpScanTask task) {
        if (!task.runtimeProbes().isEmpty()) {
            return task.runtimeProbes();
        }
        if (task.agentId().isBlank()) {
            return List.of();
        }
        return agentRegistrationStore.findById(task.agentId())
                .map(agent -> listOfRuntimeProbes(agent.metadata().get("mcpRuntimeProbes")))
                .orElse(List.of());
    }

    private String resolveAdapterPluginId(String platformType, String adapterPluginId) {
        if (adapterPluginId != null && !adapterPluginId.isBlank()) {
            PlatformAdapterPlugin adapter = platformPluginRegistry.adapters().stream()
                    .filter(candidate -> candidate.pluginId().equalsIgnoreCase(adapterPluginId))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("adapter plugin not found: " + adapterPluginId));
            if (!adapter.supportedPlatforms().contains(normalizePlatform(platformType))) {
                throw new IllegalArgumentException("adapter " + adapterPluginId + " does not support platform: " + platformType);
            }
            return adapter.pluginId();
        }

        String normalizedPlatform = normalizePlatform(platformType);
        Optional<PlatformAdapterPlugin> adapter = platformPluginRegistry.adapters().stream()
                .filter(candidate -> candidate.supportedPlatforms().contains(normalizedPlatform))
                .findFirst();
        return adapter.map(PlatformAdapterPlugin::pluginId).orElse("adapter-openai-compatible");
    }

    private String normalizePlatform(String platformType) {
        if (platformType == null || platformType.isBlank()) {
            return "generic";
        }
        return platformType.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            return properties.getGateway().getDefaultTenantId();
        }
        return tenantId;
    }

    private Map<String, Object> buildStaticScanMetadata(PlatformConnection connection, AgentRegistration agent) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.putAll(agent.metadata());
        metadata.put("connectionId", connection.connectionId());
        metadata.put("connectionName", connection.name());
        metadata.put("platformType", connection.platformType());
        metadata.put("adapterPluginId", connection.adapterPluginId());
        metadata.put("runtimeType", agent.runtimeType());
        return metadata;
    }

    private String stringValue(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value);
        return text.isBlank() ? null : text;
    }

    private List<String> listOfStrings(Object value) {
        if (!(value instanceof Iterable<?> iterable)) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (Object item : iterable) {
            if (item == null) {
                continue;
            }
            String text = item.toString().trim();
            if (!text.isBlank()) {
                result.add(text);
            }
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> listOfMaps(Object value) {
        if (!(value instanceof Iterable<?> iterable)) {
            return List.of();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : iterable) {
            if (!(item instanceof Map<?, ?> map)) {
                continue;
            }
            Map<String, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() == null) {
                    continue;
                }
                copy.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            result.add(copy);
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<com.agentsecurity.start.dto.platform.UniversalToolAssetDto> listOfTools(Object value) {
        if (!(value instanceof Iterable<?> iterable)) {
            return List.of();
        }
        List<com.agentsecurity.start.dto.platform.UniversalToolAssetDto> result = new ArrayList<>();
        for (Object item : iterable) {
            if (!(item instanceof Map<?, ?> map)) {
                continue;
            }
            Map<String, Object> payload = (Map<String, Object>) map;
            result.add(new com.agentsecurity.start.dto.platform.UniversalToolAssetDto(
                    firstNonBlank(stringValue(payload.get("toolName")), stringValue(payload.get("name"))),
                    stringValue(payload.get("description")),
                    parseRiskLevel(payload.get("riskLevel")),
                    listOfStrings(payload.get("allowedRoles")),
                    listOfStrings(payload.get("requiredArguments")),
                    asObjectMap(payload.get("schema")),
                    asInteger(payload.get("timeoutMillis")),
                    asInteger(payload.get("maxResponseBytes"))
            ));
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<com.agentsecurity.start.dto.platform.UniversalSkillAssetDto> listOfSkills(Object value) {
        if (!(value instanceof Iterable<?> iterable)) {
            return List.of();
        }
        List<com.agentsecurity.start.dto.platform.UniversalSkillAssetDto> result = new ArrayList<>();
        for (Object item : iterable) {
            if (!(item instanceof Map<?, ?> map)) {
                continue;
            }
            Map<String, Object> payload = (Map<String, Object>) map;
            result.add(new com.agentsecurity.start.dto.platform.UniversalSkillAssetDto(
                    firstNonBlank(stringValue(payload.get("skillId")), stringValue(payload.get("name"))),
                    stringValue(payload.get("name")),
                    parseRiskLevel(payload.get("riskLevel")),
                    asBoolean(payload.get("confirmRequired")),
                    listOfStrings(payload.get("toolCodes")),
                    listOfStrings(payload.get("requiredInputs")),
                    asStringMap(payload.get("resourceScopes"))
            ));
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<com.agentsecurity.start.dto.platform.UniversalA2ARouteDto> listOfRoutes(Object value) {
        if (!(value instanceof Iterable<?> iterable)) {
            return List.of();
        }
        List<com.agentsecurity.start.dto.platform.UniversalA2ARouteDto> result = new ArrayList<>();
        for (Object item : iterable) {
            if (!(item instanceof Map<?, ?> map)) {
                continue;
            }
            Map<String, Object> payload = (Map<String, Object>) map;
            result.add(new com.agentsecurity.start.dto.platform.UniversalA2ARouteDto(
                    stringValue(payload.get("fromAgentId")),
                    stringValue(payload.get("toAgentId")),
                    listOfStrings(payload.get("intents")),
                    asBoolean(payload.get("confirmRequired")),
                    stringValue(payload.get("note"))
            ));
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<McpToolDescriptor> listOfMcpTools(Object value) {
        if (!(value instanceof Iterable<?> iterable)) {
            return List.of();
        }
        List<McpToolDescriptor> result = new ArrayList<>();
        for (Object item : iterable) {
            if (!(item instanceof Map<?, ?> map)) {
                continue;
            }
            Map<String, Object> payload = (Map<String, Object>) map;
            result.add(new McpToolDescriptor(
                    stringValue(payload.get("serverName")),
                    stringValue(payload.get("toolName")),
                    stringValue(payload.get("description")),
                    asObjectMap(payload.get("inputSchema")),
                    asObjectMap(payload.get("metadata"))
            ));
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<McpRuntimeProbe> listOfRuntimeProbes(Object value) {
        if (!(value instanceof Iterable<?> iterable)) {
            return List.of();
        }
        List<McpRuntimeProbe> result = new ArrayList<>();
        for (Object item : iterable) {
            if (!(item instanceof Map<?, ?> map)) {
                continue;
            }
            Map<String, Object> payload = (Map<String, Object>) map;
            result.add(new McpRuntimeProbe(
                    stringValue(payload.get("serverName")),
                    stringValue(payload.get("toolName")),
                    asObjectMap(payload.get("sampleRequest")),
                    stringValue(payload.get("sampleResponse"))
            ));
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asObjectMap(Object value) {
        if (!(value instanceof Map<?, ?> map)) {
            return Map.of();
        }
        Map<String, Object> result = new HashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            result.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> asStringMap(Object value) {
        if (!(value instanceof Map<?, ?> map)) {
            return Map.of();
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            String key = entry.getKey().toString().trim();
            String valueText = entry.getValue().toString().trim();
            if (!key.isBlank() && !valueText.isBlank()) {
                result.put(key, valueText);
            }
        }
        return result;
    }

    private Integer asInteger(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value == null) {
            return null;
        }
        try {
            return Integer.parseInt(value.toString().trim());
        } catch (Exception ignored) {
            return null;
        }
    }

    private boolean asBoolean(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof Number number) {
            return number.intValue() == 1;
        }
        String text = value.toString().trim().toLowerCase(Locale.ROOT);
        return "true".equals(text) || "1".equals(text) || "yes".equals(text) || "y".equals(text);
    }

    private RiskLevel parseRiskLevel(Object value) {
        if (value == null) {
            return RiskLevel.MEDIUM;
        }
        try {
            return RiskLevel.valueOf(value.toString().trim().toUpperCase(Locale.ROOT));
        } catch (Exception exception) {
            return RiskLevel.MEDIUM;
        }
    }

    private String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private boolean includesSchema(McpTaskMode mode) {
        return mode == McpTaskMode.SCHEMA || mode == McpTaskMode.FULL;
    }

    private boolean includesRuntime(McpTaskMode mode) {
        return mode == McpTaskMode.RUNTIME || mode == McpTaskMode.FULL;
    }

    private Map<String, Object> buildCoverageDimension(String dimensionName,
                                                       List<String> expectedKeys,
                                                       Map<String, Long> observed) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String key : expectedKeys) {
            counts.put(key, observed.getOrDefault(key, 0L));
        }
        List<String> missing = expectedKeys.stream()
                .filter(key -> observed.getOrDefault(key, 0L) <= 0L)
                .toList();
        long hitCount = expectedKeys.size() - missing.size();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("dimension", dimensionName);
        result.put("expectedCount", expectedKeys.size());
        result.put("hitCount", hitCount);
        result.put("coverageRatio", ratio(hitCount, expectedKeys.size()));
        result.put("missingKeys", missing);
        result.put("counts", counts);
        return result;
    }

    private Map<String, Long> countModes(List<DifyWorkspaceCatalogSyncService.WorkspaceAppRecord> apps) {
        Map<String, Long> counts = new LinkedHashMap<>();
        if (apps == null) {
            return counts;
        }
        for (DifyWorkspaceCatalogSyncService.WorkspaceAppRecord app : apps) {
            String mode = firstNonBlank(normalizeDifyAppType(app.appMode()), "unknown");
            incrementCount(counts, mode);
        }
        return sortCountMap(counts);
    }

    private double ratio(long numerator, long denominator) {
        if (denominator <= 0L) {
            return numerator <= 0L ? 1.0D : 0.0D;
        }
        double value = (double) numerator / (double) denominator;
        if (value < 0D) {
            return 0D;
        }
        return Math.min(1.0D, value);
    }

    private List<AuditEvent> filterEventsByTenant(String tenantId, List<AuditEvent> events) {
        if (events == null || events.isEmpty()) {
            return List.of();
        }
        String normalizedTenant = normalizeTenant(tenantId).toLowerCase(Locale.ROOT);
        Map<String, String> traceTenantIndex = new HashMap<>();
        for (AuditEvent event : events) {
            String eventTenant = extractTenant(event.payload());
            if (eventTenant != null && !eventTenant.isBlank()) {
                traceTenantIndex.putIfAbsent(event.traceId(), eventTenant.toLowerCase(Locale.ROOT));
            }
        }
        List<AuditEvent> filtered = new ArrayList<>();
        for (AuditEvent event : events) {
            String traceTenant = traceTenantIndex.get(event.traceId());
            if (traceTenant == null || traceTenant.equals(normalizedTenant)) {
                filtered.add(event);
            }
        }
        return filtered;
    }

    private String extractTenant(Map<String, Object> payload) {
        if (payload == null || payload.isEmpty()) {
            return null;
        }
        String direct = firstNonBlank(
                stringValue(payload.get("tenantId")),
                stringValue(payload.get("tenant_id")),
                stringValue(payload.get("tenant"))
        );
        if (direct != null) {
            return direct;
        }

        String fromSecurityContext = firstNonBlank(
                readNestedString(payload.get("securityContext"), "tenantId"),
                readNestedString(payload.get("securityContext"), "tenant_id"),
                readNestedString(payload.get("traceContext"), "tenantId"),
                readNestedString(payload.get("traceContext"), "tenant_id")
        );
        if (fromSecurityContext != null) {
            return fromSecurityContext;
        }
        return readNestedString(payload.get("metadata"), "tenantId");
    }

    @SuppressWarnings("unchecked")
    private String readNestedString(Object value, String key) {
        if (!(value instanceof Map<?, ?> map) || key == null) {
            return null;
        }
        Object nested = ((Map<String, Object>) map).get(key);
        return stringValue(nested);
    }

    private Map<String, Long> countByEventType(List<AuditEvent> events) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (AuditEvent event : events) {
            incrementCount(counts, event.type().name());
        }
        return sortCountMap(counts);
    }

    private Map<String, Long> countByFlowType(List<AuditEvent> events) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (AuditEvent event : events) {
            incrementCount(counts, flowType(event.type()));
        }
        return sortCountMap(counts);
    }

    private Map<String, Long> countByRequestType(List<AuditEvent> events) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (AuditEvent event : events) {
            String requestType = requestType(event.type());
            if (requestType != null) {
                incrementCount(counts, requestType);
            }
        }
        return sortCountMap(counts);
    }

    private Map<String, Long> countByDecision(List<AuditEvent> events) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (AuditEvent event : events) {
            String decision = extractDecision(event);
            if (decision != null && !decision.isBlank()) {
                incrementCount(counts, decision);
            }
        }
        return sortCountMap(counts);
    }

    private Map<String, Long> countBySource(List<AuditEvent> events) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (AuditEvent event : events) {
            incrementCount(counts, firstNonBlank(event.source(), "unknown"));
        }
        return sortCountMap(counts);
    }

    private List<Map<String, Object>> topPayloadFieldCounts(List<AuditEvent> events, String fieldName, int limit) {
        Map<String, Long> counts = new HashMap<>();
        for (AuditEvent event : events) {
            String value = stringValue(event.payload().get(fieldName));
            if (value != null) {
                incrementCount(counts, value);
            }
        }
        return sortCountMap(counts).entrySet().stream()
                .limit(Math.max(1, limit))
                .map(entry -> Map.<String, Object>of("value", entry.getKey(), "count", entry.getValue()))
                .toList();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> topPolicyRuleHits(List<AuditEvent> events, int limit) {
        Map<String, Long> counts = new HashMap<>();
        for (AuditEvent event : events) {
            if (event == null || event.type() != AuditEventType.POLICY_HIT) {
                continue;
            }
            Object detailsObject = event.payload().get("details");
            if (!(detailsObject instanceof Map<?, ?> details)) {
                continue;
            }
            Object hitRules = ((Map<String, Object>) details).get("hitRules");
            if (!(hitRules instanceof Iterable<?> iterable)) {
                continue;
            }
            for (Object item : iterable) {
                String name = stringValue(item);
                if (name != null && !name.isBlank()) {
                    incrementCount(counts, name);
                }
            }
        }
        return sortCountMap(counts).entrySet().stream()
                .limit(Math.max(1, limit))
                .map(entry -> Map.<String, Object>of("value", entry.getKey(), "count", entry.getValue()))
                .toList();
    }

    private List<Map<String, Object>> buildRecentTraceFlows(List<AuditEvent> events, int limit) {
        if (events == null || events.isEmpty()) {
            return List.of();
        }
        Map<String, List<AuditEvent>> byTrace = events.stream()
                .collect(Collectors.groupingBy(AuditEvent::traceId));
        List<Map<String, Object>> traces = new ArrayList<>();
        for (Map.Entry<String, List<AuditEvent>> entry : byTrace.entrySet()) {
            List<AuditEvent> traceEvents = entry.getValue().stream()
                    .sorted(Comparator.comparing(AuditEvent::occurredAt))
                    .toList();
            if (traceEvents.isEmpty()) {
                continue;
            }
            List<String> flowTypes = traceEvents.stream()
                    .map(event -> flowType(event.type()))
                    .distinct()
                    .toList();
            List<String> eventTypes = traceEvents.stream()
                    .map(event -> event.type().name())
                    .toList();
            List<String> sources = traceEvents.stream()
                    .map(event -> firstNonBlank(event.source(), "unknown"))
                    .distinct()
                    .toList();
            AuditEvent lastEvent = traceEvents.get(traceEvents.size() - 1);
            AuditEvent firstEvent = traceEvents.get(0);
            traces.add(Map.of(
                    "traceId", entry.getKey(),
                    "startedAt", firstEvent.occurredAt().toString(),
                    "finishedAt", lastEvent.occurredAt().toString(),
                    "durationMillis", Math.max(0, lastEvent.occurredAt().toEpochMilli() - firstEvent.occurredAt().toEpochMilli()),
                    "eventCount", traceEvents.size(),
                    "flowTypes", flowTypes,
                    "eventTypes", eventTypes,
                    "sources", sources,
                    "decision", mergedDecisionFromEvents(traceEvents)
            ));
        }
        return traces.stream()
                .sorted((left, right) -> String.valueOf(right.get("finishedAt")).compareTo(String.valueOf(left.get("finishedAt"))))
                .limit(Math.max(1, limit))
                .toList();
    }

    private String mergedDecisionFromEvents(List<AuditEvent> events) {
        String merged = "ALLOW";
        for (AuditEvent event : events) {
            String current = extractDecision(event);
            if (current == null) {
                continue;
            }
            if (severity(current) > severity(merged)) {
                merged = current;
            }
        }
        return merged;
    }

    private String extractDecision(AuditEvent event) {
        if (event == null) {
            return null;
        }
        if (event.type().name().endsWith("_BLOCKED")) {
            return "BLOCK";
        }

        String decision = normalizeDecisionToken(event.payload().get("decision"));
        if (decision != null) {
            return decision;
        }
        return normalizeDecisionToken(event.payload().get("action"));
    }

    @SuppressWarnings("unchecked")
    private String normalizeDecisionToken(Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof Map<?, ?> map) {
            Object action = ((Map<String, Object>) map).get("action");
            if (action != null) {
                return normalizeDecisionToken(action);
            }
        }

        String text = raw.toString().trim().toUpperCase(Locale.ROOT);
        if (text.isBlank()) {
            return null;
        }
        if (text.contains("ASK_USER")) {
            return "ASK_USER";
        }
        if (text.contains("BLOCK")) {
            return "BLOCK";
        }
        if (text.contains("MASK")) {
            return "MASK";
        }
        if (text.contains("DEFER")) {
            return "DEFER";
        }
        if (text.contains("ALLOW")) {
            return "ALLOW";
        }
        return null;
    }

    private String flowType(AuditEventType type) {
        if (type == null) {
            return "other";
        }
        String name = type.name();
        if (name.startsWith("MODEL_")) {
            return "model";
        }
        if (name.startsWith("TOOL_")) {
            return "tool";
        }
        if (name.startsWith("SKILL_")) {
            return "skill";
        }
        if (name.startsWith("A2A_")) {
            return "a2a";
        }
        if (name.startsWith("KB_")) {
            return "kb";
        }
        if (name.startsWith("MCP_")) {
            return "mcp";
        }
        if (name.startsWith("CONTROL_")) {
            return "control";
        }
        if ("POLICY_HIT".equals(name)) {
            return "policy";
        }
        if ("OUTPUT".equals(name)) {
            return "output";
        }
        return "other";
    }

    private String requestType(AuditEventType type) {
        if (type == null) {
            return null;
        }
        return switch (type) {
            case MODEL_REQUEST -> "model";
            case TOOL_REQUEST -> "tool";
            case SKILL_REQUEST -> "skill";
            case A2A_REQUEST -> "a2a";
            case MCP_SCAN -> "mcp-scan";
            case CONTROL_SYNC -> "control-sync";
            case KB_INGESTED -> "kb-ingest";
            case KB_QUARANTINED -> "kb-quarantine";
            default -> null;
        };
    }

    private void incrementCount(Map<String, Long> counts, String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        counts.put(key, counts.getOrDefault(key, 0L) + 1L);
    }

    private Map<String, Long> sortCountMap(Map<String, Long> counts) {
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry::getKey))
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        Map.Entry::getValue,
                        (left, right) -> left,
                        LinkedHashMap::new
                ));
    }

    private Map<String, Long> topCountMap(Map<String, Long> counts, int limit) {
        return sortCountMap(counts).entrySet().stream()
                .limit(Math.max(1, limit))
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        Map.Entry::getValue,
                        (left, right) -> left,
                        LinkedHashMap::new
                ));
    }

    private record DifyCatalogSyncOutcome(
            int configuredApps,
            int syncedAgents,
            int skippedApps,
            int failedApps,
            int prunedAgents,
            List<Map<String, Object>> appResults
    ) {
    }
}
