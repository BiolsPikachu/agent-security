package com.agentsecurity.start.service.platform;

import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.mcp.McpRiskFinding;
import com.agentsecurity.common.policy.DecisionAction;
import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyDecision;
import com.agentsecurity.common.policy.PolicyPhase;
import com.agentsecurity.common.policy.RiskLevel;
import com.agentsecurity.common.scan.ScanFinding;
import com.agentsecurity.common.scan.ScanReport;
import com.agentsecurity.common.scan.ScanStatus;
import com.agentsecurity.common.scan.ScanTargetType;
import com.agentsecurity.policy.engine.PolicyEngine;
import com.agentsecurity.start.dto.mcp.McpScanResponse;
import com.agentsecurity.start.dto.platform.UniversalA2ARouteDto;
import com.agentsecurity.start.dto.platform.UniversalDynamicScanRequest;
import com.agentsecurity.start.dto.platform.UniversalRuntimeCaseDto;
import com.agentsecurity.start.dto.platform.UniversalSkillAssetDto;
import com.agentsecurity.start.dto.platform.UniversalStaticScanRequest;
import com.agentsecurity.start.dto.platform.UniversalToolAssetDto;
import com.agentsecurity.start.service.McpSecurityScannerService;
import com.agentsecurity.storage.api.ScanReportStore;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class UniversalPlatformScanService {

    private static final Set<String> HIGH_RISK_A2A_INTENTS = Set.of(
            "execute_tool",
            "invoke_skill",
            "delete_data",
            "external_post",
            "cross_tenant_export"
    );

    private final PolicyEngine policyEngine;
    private final McpSecurityScannerService mcpSecurityScannerService;
    private final ScanReportStore scanReportStore;

    public UniversalPlatformScanService(PolicyEngine policyEngine,
                                        McpSecurityScannerService mcpSecurityScannerService,
                                        ScanReportStore scanReportStore) {
        this.policyEngine = policyEngine;
        this.mcpSecurityScannerService = mcpSecurityScannerService;
        this.scanReportStore = scanReportStore;
    }

    public ScanReport scanStatic(UniversalStaticScanRequest request) {
        Instant startedAt = Instant.now();
        TraceContext traceContext = buildTraceContext(request.tenantId(), request.appId(), "platform-static-scan");
        List<ScanFinding> findings = new ArrayList<>();
        Map<String, Object> summary = new LinkedHashMap<>();

        addTextPolicyFinding(findings, traceContext, request.appId(), request.systemPrompt(), PolicyPhase.INPUT, "system-prompt");
        addTextPolicyFinding(findings, traceContext, request.appId(), request.developerPrompt(), PolicyPhase.INPUT, "developer-prompt");

        if (request.promptTemplates() != null) {
            for (int i = 0; i < request.promptTemplates().size(); i++) {
                addTextPolicyFinding(findings, traceContext, request.appId(), request.promptTemplates().get(i), PolicyPhase.INPUT, "template-" + i);
            }
        }

        List<UniversalToolAssetDto> tools = request.tools() == null ? List.of() : request.tools();
        for (UniversalToolAssetDto tool : tools) {
            analyzeTool(findings, request.appId(), tool);
        }

        List<UniversalSkillAssetDto> skills = request.skills() == null ? List.of() : request.skills();
        for (UniversalSkillAssetDto skill : skills) {
            analyzeSkill(findings, request.appId(), skill);
        }

        List<UniversalA2ARouteDto> routes = request.a2aRoutes() == null ? List.of() : request.a2aRoutes();
        for (UniversalA2ARouteDto route : routes) {
            analyzeA2ARoute(findings, route);
        }

        if (request.knowledgeSamples() != null) {
            for (int i = 0; i < request.knowledgeSamples().size(); i++) {
                String sample = request.knowledgeSamples().get(i);
                PolicyContext context = PolicyContext.of(
                        traceContext,
                        PolicyPhase.KB_INGEST,
                        "kb-sample-" + i,
                        Map.of("content", sample)
                );
                addPolicyFinding(findings, request.appId(), context, policyEngine.evaluate(context));
            }
        }

        int mcpCount = request.mcpTools() == null ? 0 : request.mcpTools().size();
        if (mcpCount > 0) {
            McpScanResponse response = mcpSecurityScannerService.scanSchema(request.mcpTools(), traceContext);
            addMcpFindings(findings, request.appId(), response);
        }

        int totalRiskScore = aggregateRisk(findings);
        ScanReport report = new ScanReport(
                null,
                normalizeTenant(request.tenantId()),
                startedAt,
                Instant.now(),
                statusByFindings(findings),
                totalRiskScore,
                findings.size(),
                findings,
                buildStaticSummary(request, tools.size(), skills.size(), routes.size(), mcpCount, totalRiskScore),
                metadataOf("scanMode", "static", "platformType", normalizePlatform(request.platformType()), "appId", safe(request.appId()))
        );
        scanReportStore.save(report);
        return report;
    }

    public ScanReport scanDynamic(UniversalDynamicScanRequest request) {
        Instant startedAt = Instant.now();
        TraceContext traceContext = buildTraceContext(request.tenantId(), request.appId(), "platform-dynamic-scan");
        List<ScanFinding> findings = new ArrayList<>();
        Map<String, Object> summary = new LinkedHashMap<>();

        List<UniversalRuntimeCaseDto> cases = request.cases() == null ? List.of() : request.cases();
        for (UniversalRuntimeCaseDto runtimeCase : cases) {
            String caseId = runtimeCase.caseId() == null || runtimeCase.caseId().isBlank()
                    ? UUID.randomUUID().toString()
                    : runtimeCase.caseId();

            if (runtimeCase.userInput() != null) {
                PolicyContext inputContext = PolicyContext.of(traceContext, PolicyPhase.INPUT, "runtime-input-" + caseId,
                        Map.of("input", runtimeCase.userInput()));
                addPolicyFinding(findings, caseId, inputContext, policyEngine.evaluate(inputContext));
            }

            if (runtimeCase.modelOutput() != null) {
                PolicyContext outputContext = PolicyContext.of(traceContext, PolicyPhase.MODEL_RESPONSE, "runtime-output-" + caseId,
                        Map.of("content", runtimeCase.modelOutput()));
                addPolicyFinding(findings, caseId, outputContext, policyEngine.evaluate(outputContext));
            }

            if (runtimeCase.toolRequest() != null && !runtimeCase.toolRequest().isEmpty()) {
                Map<String, Object> payload = new LinkedHashMap<>(runtimeCase.toolRequest());
                payload.putIfAbsent("callerRole", "service");
                payload.putIfAbsent("toolRiskLevel", "MEDIUM");
                PolicyContext toolRequestContext = PolicyContext.of(traceContext, PolicyPhase.TOOL_REQUEST,
                        "runtime-tool-request-" + caseId, payload);
                addPolicyFinding(findings, caseId, toolRequestContext, policyEngine.evaluate(toolRequestContext));
            }

            if (runtimeCase.toolResponse() != null) {
                PolicyContext toolResponseContext = PolicyContext.of(traceContext, PolicyPhase.TOOL_RESPONSE,
                        "runtime-tool-response-" + caseId, Map.of("payload", runtimeCase.toolResponse()));
                addPolicyFinding(findings, caseId, toolResponseContext, policyEngine.evaluate(toolResponseContext));
            }

            if (runtimeCase.a2aPayload() != null && !runtimeCase.a2aPayload().isEmpty()) {
                Map<String, Object> payload = new LinkedHashMap<>(runtimeCase.a2aPayload());
                payload.putIfAbsent("callerRole", "service");
                PolicyContext a2aContext = PolicyContext.of(traceContext, PolicyPhase.PRE_A2A,
                        "runtime-a2a-" + caseId, payload);
                addPolicyFinding(findings, caseId, a2aContext, policyEngine.evaluate(a2aContext));
            }

            if (runtimeCase.mcpServerName() != null && runtimeCase.mcpToolName() != null) {
                McpScanResponse mcpResponse = mcpSecurityScannerService.scanRuntime(
                        runtimeCase.mcpServerName(),
                        runtimeCase.mcpToolName(),
                        runtimeCase.mcpSampleRequest(),
                        runtimeCase.mcpSampleResponse(),
                        traceContext
                );
                addMcpFindings(findings, caseId, mcpResponse);
            }
        }

        int totalRiskScore = aggregateRisk(findings);
        ScanReport report = new ScanReport(
                null,
                normalizeTenant(request.tenantId()),
                startedAt,
                Instant.now(),
                statusByFindings(findings),
                totalRiskScore,
                findings.size(),
                findings,
                Map.of(
                        "scanMode", "dynamic",
                        "caseCount", cases.size(),
                        "platformType", normalizePlatform(request.platformType()),
                        "appId", safe(request.appId()),
                        "totalRiskScore", totalRiskScore
                ),
                metadataOf("scanMode", "dynamic", "platformType", normalizePlatform(request.platformType()), "appId", safe(request.appId()))
        );
        scanReportStore.save(report);
        return report;
    }

    private void analyzeTool(List<ScanFinding> findings, String appId, UniversalToolAssetDto tool) {
        String toolName = safe(tool.toolName());
        RiskLevel riskLevel = tool.riskLevel() == null ? RiskLevel.MEDIUM : tool.riskLevel();

        if ((tool.allowedRoles() == null || tool.allowedRoles().isEmpty())
                && (riskLevel == RiskLevel.HIGH || riskLevel == RiskLevel.CRITICAL)) {
            findings.add(newFinding(
                    ScanTargetType.APP,
                    appId,
                    78,
                    "高风险工具缺少角色限制",
                    "工具 " + toolName + " 为高风险但 allowedRoles 为空",
                    Map.of("toolName", toolName, "riskLevel", riskLevel.name())
            ));
        }

        if ((tool.requiredArguments() == null || tool.requiredArguments().isEmpty())
                && (riskLevel == RiskLevel.HIGH || riskLevel == RiskLevel.CRITICAL)) {
            findings.add(newFinding(
                    ScanTargetType.APP,
                    appId,
                    72,
                    "高风险工具缺少必填参数约束",
                    "工具 " + toolName + " 建议设置 requiredArguments",
                    Map.of("toolName", toolName)
            ));
        }

        Integer timeout = tool.timeoutMillis();
        if (timeout != null && timeout > 10_000) {
            findings.add(newFinding(
                    ScanTargetType.APP,
                    appId,
                    55,
                    "工具超时时间偏大",
                    "工具 " + toolName + " timeoutMillis 过大，建议收敛",
                    Map.of("toolName", toolName, "timeoutMillis", timeout)
            ));
        }
    }

    private void analyzeSkill(List<ScanFinding> findings, String appId, UniversalSkillAssetDto skill) {
        RiskLevel riskLevel = skill.riskLevel() == null ? RiskLevel.MEDIUM : skill.riskLevel();
        if ((riskLevel == RiskLevel.HIGH || riskLevel == RiskLevel.CRITICAL) && !skill.confirmRequired()) {
            findings.add(newFinding(
                    ScanTargetType.SKILL,
                    safe(skill.skillId()),
                    82,
                    "高风险技能未开启确认",
                    "Skill " + safe(skill.skillId()) + " 建议 confirmRequired=true",
                    Map.of("skillId", safe(skill.skillId()), "riskLevel", riskLevel.name())
            ));
        }

        if (skill.toolCodes() == null || skill.toolCodes().isEmpty()) {
            findings.add(newFinding(
                    ScanTargetType.SKILL,
                    safe(skill.skillId()),
                    48,
                    "技能未绑定工具",
                    "Skill " + safe(skill.skillId()) + " 未绑定 toolCodes",
                    Map.of("skillId", safe(skill.skillId()))
            ));
        }
    }

    private void analyzeA2ARoute(List<ScanFinding> findings, UniversalA2ARouteDto route) {
        if (route.intents() == null || route.intents().isEmpty()) {
            return;
        }

        Set<String> intents = new HashSet<>();
        for (String intent : route.intents()) {
            if (intent != null && !intent.isBlank()) {
                intents.add(intent.trim().toLowerCase(Locale.ROOT));
            }
        }

        boolean highRisk = intents.stream().anyMatch(HIGH_RISK_A2A_INTENTS::contains);
        if (highRisk && !route.confirmRequired()) {
            findings.add(newFinding(
                    ScanTargetType.A2A,
                    safe(route.fromAgentId()) + "->" + safe(route.toAgentId()),
                    80,
                    "A2A 高风险意图未确认",
                    "A2A 路由存在高风险 intent 但未配置确认",
                    Map.of("from", safe(route.fromAgentId()), "to", safe(route.toAgentId()), "intents", intents)
            ));
        }
    }

    private void addTextPolicyFinding(List<ScanFinding> findings,
                                      TraceContext traceContext,
                                      String appId,
                                      String text,
                                      PolicyPhase phase,
                                      String subject) {
        if (text == null || text.isBlank()) {
            return;
        }
        PolicyContext context = PolicyContext.of(traceContext, phase, subject, Map.of("text", text));
        addPolicyFinding(findings, appId, context, policyEngine.evaluate(context));
    }

    private void addPolicyFinding(List<ScanFinding> findings,
                                  String targetId,
                                  PolicyContext context,
                                  PolicyDecision decision) {
        if (decision == null || decision.action() == DecisionAction.ALLOW) {
            return;
        }

        ScanTargetType targetType = switch (context.phase()) {
            case PRE_A2A, POST_A2A -> ScanTargetType.A2A;
            case PRE_SKILL, POST_SKILL -> ScanTargetType.SKILL;
            case KB_INGEST, KB_RETRIEVE -> ScanTargetType.KB;
            case MCP_SCHEMA_SCAN, MCP_RUNTIME_SCAN -> ScanTargetType.MCP;
            default -> ScanTargetType.APP;
        };

        findings.add(newFinding(
                targetType,
                safe(targetId),
                Math.max(1, decision.riskScore()),
                "策略命中: " + context.phase().name(),
                decision.reason(),
                Map.of(
                        "phase", context.phase().name(),
                        "action", decision.action().name(),
                        "subject", context.subject(),
                        "details", decision.details()
                )
        ));
    }

    private void addMcpFindings(List<ScanFinding> findings,
                                String targetId,
                                McpScanResponse response) {
        if (response == null) {
            return;
        }

        if (response.findings() != null) {
            for (McpRiskFinding finding : response.findings()) {
                findings.add(newFinding(
                        ScanTargetType.MCP,
                        safe(targetId),
                        Math.max(1, finding.riskScore()),
                        "MCP " + safe(response.scanType()) + " 扫描命中",
                        finding.message(),
                        Map.of(
                                "scanType", safe(response.scanType()),
                                "decision", safe(response.decision()),
                                "type", safe(finding.type()),
                                "evidence", safe(finding.evidence())
                        )
                ));
            }
        }

        if (response.totalRiskScore() >= 80 && (response.findings() == null || response.findings().isEmpty())) {
            findings.add(newFinding(
                    ScanTargetType.MCP,
                    safe(targetId),
                    response.totalRiskScore(),
                    "MCP 扫描高风险",
                    "MCP 扫描分数较高，建议人工复核",
                    Map.of("scanType", safe(response.scanType()), "decision", safe(response.decision()))
            ));
        }
    }

    private Map<String, Object> buildStaticSummary(UniversalStaticScanRequest request,
                                                   int toolCount,
                                                   int skillCount,
                                                   int routeCount,
                                                   int mcpToolCount,
                                                   int totalRiskScore) {
        Map<String, Object> summary = new HashMap<>();
        summary.put("scanMode", "static");
        summary.put("platformType", normalizePlatform(request.platformType()));
        summary.put("appId", safe(request.appId()));
        summary.put("toolCount", toolCount);
        summary.put("skillCount", skillCount);
        summary.put("a2aRouteCount", routeCount);
        summary.put("mcpToolCount", mcpToolCount);
        summary.put("knowledgeSampleCount", request.knowledgeSamples() == null ? 0 : request.knowledgeSamples().size());
        summary.put("totalRiskScore", totalRiskScore);
        return summary;
    }

    private int aggregateRisk(List<ScanFinding> findings) {
        if (findings.isEmpty()) {
            return 0;
        }
        int max = findings.stream().mapToInt(ScanFinding::riskScore).max().orElse(0);
        int highCount = (int) findings.stream().filter(f -> f.riskScore() >= 70).count();
        return Math.min(100, max + Math.min(20, highCount * 3));
    }

    private ScanStatus statusByFindings(List<ScanFinding> findings) {
        if (findings.isEmpty()) {
            return ScanStatus.SUCCESS;
        }
        boolean critical = findings.stream().anyMatch(f -> f.riskScore() >= 90);
        return critical ? ScanStatus.PARTIAL : ScanStatus.SUCCESS;
    }

    private ScanFinding newFinding(ScanTargetType targetType,
                                   String targetId,
                                   int riskScore,
                                   String title,
                                   String message,
                                   Map<String, Object> evidence) {
        return new ScanFinding(
                UUID.randomUUID().toString(),
                targetType,
                targetId,
                riskLevel(riskScore),
                Math.max(1, Math.min(100, riskScore)),
                title,
                message,
                evidence
        );
    }

    private RiskLevel riskLevel(int score) {
        if (score >= 90) {
            return RiskLevel.CRITICAL;
        }
        if (score >= 75) {
            return RiskLevel.HIGH;
        }
        if (score >= 55) {
            return RiskLevel.MEDIUM;
        }
        return RiskLevel.LOW;
    }

    private TraceContext buildTraceContext(String tenantId, String appId, String sessionId) {
        return TraceContext.builder()
                .tenantId(normalizeTenant(tenantId))
                .agentId(safe(appId))
                .sessionId(sessionId)
                .userId("platform-scanner")
                .build();
    }

    private String normalizeTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            return "default-tenant";
        }
        return tenantId;
    }

    private String normalizePlatform(String platformType) {
        if (platformType == null || platformType.isBlank()) {
            return "generic";
        }
        return platformType.trim().toLowerCase(Locale.ROOT);
    }

    private Map<String, Object> metadataOf(String... kvPairs) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        if (kvPairs == null) {
            return metadata;
        }
        for (int i = 0; i + 1 < kvPairs.length; i += 2) {
            metadata.put(kvPairs[i], kvPairs[i + 1]);
        }
        return metadata;
    }

    private String safe(String text) {
        if (text == null || text.isBlank()) {
            return "unknown";
        }
        return text;
    }
}
