package com.agentsecurity.start.service.scan;

import com.agentsecurity.common.audit.AuditEvent;
import com.agentsecurity.common.audit.AuditEventType;
import com.agentsecurity.common.graph.A2AGraphEdge;
import com.agentsecurity.common.graph.A2AGraphNode;
import com.agentsecurity.common.graph.A2AGraphSnapshot;
import com.agentsecurity.common.kb.KnowledgeChunk;
import com.agentsecurity.common.kb.KnowledgeChunkStatus;
import com.agentsecurity.common.policy.RiskLevel;
import com.agentsecurity.common.scan.ScanFinding;
import com.agentsecurity.common.scan.ScanReport;
import com.agentsecurity.common.scan.ScanStatus;
import com.agentsecurity.common.scan.ScanTargetType;
import com.agentsecurity.common.skill.SkillDefinition;
import com.agentsecurity.common.tool.ToolDefinition;
import com.agentsecurity.start.config.properties.GatewayRuntimeProperties;
import com.agentsecurity.storage.api.AuditEventStore;
import com.agentsecurity.storage.api.KnowledgeChunkStore;
import com.agentsecurity.storage.api.ScanReportStore;
import com.agentsecurity.storage.api.SkillDefinitionStore;
import com.agentsecurity.storage.api.ToolDefinitionStore;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

public class OfflineScanService {

    private final GatewayRuntimeProperties properties;
    private final ToolDefinitionStore toolDefinitionStore;
    private final SkillDefinitionStore skillDefinitionStore;
    private final KnowledgeChunkStore knowledgeChunkStore;
    private final AuditEventStore auditEventStore;
    private final ScanReportStore scanReportStore;
    private final A2AGraphSink a2aGraphSink;
    private final AtomicReference<A2AGraphSnapshot> latestGraph = new AtomicReference<>(
            new A2AGraphSnapshot("a2a-graph", Instant.now(), List.of(), List.of())
    );

    public OfflineScanService(GatewayRuntimeProperties properties,
                              ToolDefinitionStore toolDefinitionStore,
                              SkillDefinitionStore skillDefinitionStore,
                              KnowledgeChunkStore knowledgeChunkStore,
                              AuditEventStore auditEventStore,
                              ScanReportStore scanReportStore,
                              A2AGraphSink a2aGraphSink) {
        this.properties = properties;
        this.toolDefinitionStore = toolDefinitionStore;
        this.skillDefinitionStore = skillDefinitionStore;
        this.knowledgeChunkStore = knowledgeChunkStore;
        this.auditEventStore = auditEventStore;
        this.scanReportStore = scanReportStore;
        this.a2aGraphSink = a2aGraphSink;
    }

    public ScanReport runFullScan(String tenantId, String trigger) {
        Instant startedAt = Instant.now();
        List<ScanFinding> findings = new ArrayList<>();
        Map<String, Object> summary = new LinkedHashMap<>();

        scanApp(findings, summary);
        scanSkills(findings, summary);
        scanKnowledgeBase(findings, summary);

        List<AuditEvent> recentEvents = auditEventStore.queryRecent(Math.max(100, properties.getOfflineScan().getRecentAuditLimit()));
        scanMcp(findings, summary, recentEvents);
        A2AGraphSnapshot snapshot = scanA2AGraph(findings, summary, recentEvents);

        latestGraph.set(snapshot);
        try {
            a2aGraphSink.persist(snapshot);
            summary.put("graphSink", a2aGraphSink.name());
        } catch (Exception exception) {
            findings.add(newFinding(
                    ScanTargetType.A2A,
                    "a2a-graph",
                    65,
                    "A2A 图持久化失败",
                    "离线扫描图谱写入失败，图展示能力可能受影响",
                    Map.of("sink", a2aGraphSink.name(), "error", truncate(exception.getMessage(), 300))
            ));
        }

        int totalRiskScore = aggregateRisk(findings);
        ScanStatus status = findings.stream().anyMatch(finding -> finding.riskScore() >= 85)
                ? ScanStatus.PARTIAL
                : ScanStatus.SUCCESS;

        String resolvedTenant = tenantId == null || tenantId.isBlank()
                ? properties.getOfflineScan().getTenantId()
                : tenantId;

        ScanReport report = new ScanReport(
                null,
                resolvedTenant,
                startedAt,
                Instant.now(),
                status,
                totalRiskScore,
                findings.size(),
                findings,
                summary,
                Map.of(
                        "trigger", trigger == null ? "manual" : trigger,
                        "storageMode", properties.getStorage().getMode(),
                        "scanVersion", "v1"
                )
        );

        scanReportStore.save(report);
        return report;
    }

    public Optional<ScanReport> findByReportId(String reportId) {
        return scanReportStore.findByReportId(reportId);
    }

    public List<ScanReport> listRecent(int limit) {
        return scanReportStore.listRecent(limit);
    }

    public A2AGraphSnapshot latestGraph() {
        return latestGraph.get();
    }

    public A2AGraphSnapshot rebuildGraphOnly() {
        List<AuditEvent> recentEvents = auditEventStore.queryRecent(Math.max(100, properties.getOfflineScan().getRecentAuditLimit()));
        A2AGraphSnapshot snapshot = buildA2AGraph(recentEvents);
        latestGraph.set(snapshot);
        return snapshot;
    }

    private void scanApp(List<ScanFinding> findings, Map<String, Object> summary) {
        int score = 0;
        List<String> risks = new ArrayList<>();

        if (!properties.getAuth().isEnabled()) {
            score = Math.max(score, 95);
            risks.add("auth_disabled");
            findings.add(newFinding(
                    ScanTargetType.APP,
                    "gateway-auth",
                    95,
                    "鉴权被禁用",
                    "当前网关未启用鉴权，生产环境风险极高",
                    Map.of("authEnabled", false)
            ));
        }

        String authMode = normalize(properties.getAuth().getMode());
        if ("api-key".equals(authMode)) {
            score = Math.max(score, 55);
            risks.add("auth_mode_api_key_only");
            findings.add(newFinding(
                    ScanTargetType.APP,
                    "gateway-auth",
                    55,
                    "鉴权模式较弱",
                    "当前仅使用 API Key，建议升级到 JWT 或 JWT+mTLS",
                    Map.of("authMode", authMode)
            ));
        }

        if (!properties.getA2a().isSignatureEnabled()) {
            score = Math.max(score, 85);
            risks.add("a2a_signature_disabled");
            findings.add(newFinding(
                    ScanTargetType.APP,
                    "a2a-signature",
                    85,
                    "A2A 签名关闭",
                    "A2A 签名关闭会增加篡改和伪造风险",
                    Map.of("signatureEnabled", false)
            ));
        }

        String storageMode = normalize(properties.getStorage().getMode());
        if ("memory".equals(storageMode)) {
            score = Math.max(score, 60);
            risks.add("storage_memory_only");
            findings.add(newFinding(
                    ScanTargetType.APP,
                    "storage",
                    60,
                    "仅使用内存存储",
                    "当前存储模式为 memory，重启后审计和报告会丢失",
                    Map.of("storageMode", storageMode)
            ));
        }

        summary.put("appRiskScore", score);
        summary.put("appRiskFlags", risks);
    }

    private void scanSkills(List<ScanFinding> findings, Map<String, Object> summary) {
        List<SkillDefinition> skills = new ArrayList<>(skillDefinitionStore.findAll());
        int highRiskSkills = 0;

        for (SkillDefinition skill : skills) {
            if ((skill.riskLevel() == RiskLevel.HIGH || skill.riskLevel() == RiskLevel.CRITICAL) && !skill.confirmRequired()) {
                highRiskSkills++;
                findings.add(newFinding(
                        ScanTargetType.SKILL,
                        skill.skillId(),
                        82,
                        "高风险 Skill 未启用确认",
                        "高风险 Skill 建议设置 confirmRequired=true",
                        Map.of("skillId", skill.skillId(), "riskLevel", skill.riskLevel().name())
                ));
            }

            if (skill.toolCodes().isEmpty()) {
                findings.add(newFinding(
                        ScanTargetType.SKILL,
                        skill.skillId(),
                        48,
                        "Skill 无工具步骤",
                        "该 Skill 未绑定任何 Tool，建议确认是否为配置错误",
                        Map.of("skillId", skill.skillId())
                ));
            }

            if (skill.resourceScopes().isEmpty() && (skill.riskLevel() == RiskLevel.HIGH || skill.riskLevel() == RiskLevel.CRITICAL)) {
                findings.add(newFinding(
                        ScanTargetType.SKILL,
                        skill.skillId(),
                        68,
                        "高风险 Skill 缺少资源范围",
                        "建议为高风险 Skill 增加 resourceScopes 约束",
                        Map.of("skillId", skill.skillId())
                ));
            }
        }

        summary.put("skillCount", skills.size());
        summary.put("highRiskSkillCount", highRiskSkills);
    }

    private void scanKnowledgeBase(List<ScanFinding> findings, Map<String, Object> summary) {
        List<KnowledgeChunk> active = new ArrayList<>(knowledgeChunkStore.findByStatus(KnowledgeChunkStatus.ACTIVE));
        List<KnowledgeChunk> quarantined = new ArrayList<>(knowledgeChunkStore.findByStatus(KnowledgeChunkStatus.QUARANTINED));
        List<KnowledgeChunk> deleted = new ArrayList<>(knowledgeChunkStore.findByStatus(KnowledgeChunkStatus.DELETED));

        if (!quarantined.isEmpty()) {
            KnowledgeChunk top = quarantined.stream()
                    .max(Comparator.comparingInt(KnowledgeChunk::riskScore))
                    .orElse(quarantined.get(0));

            findings.add(newFinding(
                    ScanTargetType.KB,
                    top.docId(),
                    Math.max(70, top.riskScore()),
                    "知识库存在隔离内容",
                    "检测到已隔离 chunk，建议完成人工复核与影响面分析",
                    Map.of(
                            "quarantinedCount", quarantined.size(),
                            "sampleChunkId", top.chunkId(),
                            "sampleRiskScore", top.riskScore(),
                            "sampleReason", top.riskReason()
                    )
            ));
        }

        int highRiskActive = (int) active.stream().filter(chunk -> chunk.riskScore() >= 85).count();
        if (highRiskActive > 0) {
            findings.add(newFinding(
                    ScanTargetType.KB,
                    "active-chunks",
                    80,
                    "活跃知识片段包含高风险内容",
                    "存在高风险 ACTIVE chunk，建议重新扫描并降级或隔离",
                    Map.of("highRiskActiveCount", highRiskActive)
            ));
        }

        summary.put("kbActiveCount", active.size());
        summary.put("kbQuarantinedCount", quarantined.size());
        summary.put("kbDeletedCount", deleted.size());
    }

    private void scanMcp(List<ScanFinding> findings,
                         Map<String, Object> summary,
                         List<AuditEvent> recentEvents) {
        long mcpScanCount = recentEvents.stream().filter(event -> event.type() == AuditEventType.MCP_SCAN).count();
        int maxRisk = recentEvents.stream()
                .filter(event -> event.type() == AuditEventType.MCP_SCAN)
                .mapToInt(event -> intValue(event.payload().get("totalRiskScore"), 0))
                .max()
                .orElse(0);

        if (maxRisk >= 75) {
            findings.add(newFinding(
                    ScanTargetType.MCP,
                    "mcp-runtime",
                    maxRisk,
                    "MCP 扫描存在高风险命中",
                    "最近 MCP 扫描记录中出现高风险项，建议排查 schema 与运行时输入输出",
                    Map.of("maxRisk", maxRisk, "eventCount", mcpScanCount)
            ));
        }

        summary.put("mcpScanEventCount", mcpScanCount);
        summary.put("mcpMaxRisk", maxRisk);
    }

    private A2AGraphSnapshot scanA2AGraph(List<ScanFinding> findings,
                                          Map<String, Object> summary,
                                          List<AuditEvent> recentEvents) {
        A2AGraphSnapshot snapshot = buildA2AGraph(recentEvents);

        Map<String, Integer> fanOut = new HashMap<>();
        for (A2AGraphEdge edge : snapshot.edges()) {
            fanOut.merge(edge.fromAgentId(), 1, Integer::sum);
            if (edge.maxRiskScore() >= 85) {
                findings.add(newFinding(
                        ScanTargetType.A2A,
                        edge.fromAgentId() + "->" + edge.toAgentId(),
                        edge.maxRiskScore(),
                        "A2A 边存在高风险调用",
                        "A2A 调用链中出现高风险边，建议检查 intent 与消息内容",
                        Map.of(
                                "from", edge.fromAgentId(),
                                "to", edge.toAgentId(),
                                "intent", edge.intent(),
                                "count", edge.count(),
                                "maxRiskScore", edge.maxRiskScore()
                        )
                ));
            }
        }

        for (Map.Entry<String, Integer> entry : fanOut.entrySet()) {
            if (entry.getValue() >= 10) {
                findings.add(newFinding(
                        ScanTargetType.A2A,
                        entry.getKey(),
                        72,
                        "A2A 节点扇出过高",
                        "单 Agent 触达下游节点过多，建议拆分权限或做网关限流",
                        Map.of("agentId", entry.getKey(), "fanOut", entry.getValue())
                ));
            }
        }

        if (properties.getOfflineScan().getGraph().isDetectCycles() && hasCycle(snapshot)) {
            findings.add(newFinding(
                    ScanTargetType.A2A,
                    "a2a-cycle",
                    78,
                    "A2A 图存在循环路径",
                    "检测到 Agent 调用环路，可能导致风险放大或死循环",
                    Map.of("graphId", snapshot.graphId())
            ));
        }

        summary.put("a2aNodeCount", snapshot.nodes().size());
        summary.put("a2aEdgeCount", snapshot.edges().size());
        summary.put("a2aGraphId", snapshot.graphId());
        return snapshot;
    }

    private A2AGraphSnapshot buildA2AGraph(List<AuditEvent> recentEvents) {
        Map<String, NodeAccumulator> nodeAcc = new HashMap<>();
        Map<String, EdgeAccumulator> edgeAcc = new HashMap<>();

        for (AuditEvent event : recentEvents) {
            if (event.type() != AuditEventType.A2A_REQUEST && event.type() != AuditEventType.A2A_BLOCKED) {
                continue;
            }

            String from = stringValue(event.payload().get("fromAgentId"));
            String to = stringValue(event.payload().get("toAgentId"));
            String intent = firstNonBlank(stringValue(event.payload().get("intent")), "relay_text");
            if (from == null || to == null) {
                continue;
            }

            int riskScore = intValue(event.payload().get("riskScore"), event.type() == AuditEventType.A2A_BLOCKED ? 85 : 0);
            String key = from + "->" + to + "#" + intent;
            EdgeAccumulator edge = edgeAcc.computeIfAbsent(key, unused -> new EdgeAccumulator(from, to, intent));
            edge.count += 1;
            edge.maxRiskScore = Math.max(edge.maxRiskScore, riskScore);

            NodeAccumulator fromNode = nodeAcc.computeIfAbsent(from, NodeAccumulator::new);
            NodeAccumulator toNode = nodeAcc.computeIfAbsent(to, NodeAccumulator::new);
            fromNode.outDegree += 1;
            toNode.inDegree += 1;
            fromNode.maxRiskScore = Math.max(fromNode.maxRiskScore, riskScore);
            toNode.maxRiskScore = Math.max(toNode.maxRiskScore, riskScore);
        }

        int maxEdges = Math.max(1, properties.getOfflineScan().getGraph().getMaxEdges());
        List<A2AGraphEdge> edges = edgeAcc.values().stream()
                .sorted(Comparator.comparingLong((EdgeAccumulator edge) -> edge.count).reversed())
                .limit(maxEdges)
                .map(edge -> new A2AGraphEdge(
                        edge.fromAgentId,
                        edge.toAgentId,
                        edge.intent,
                        edge.count,
                        edge.maxRiskScore,
                        Map.of()
                ))
                .toList();

        Set<String> includedAgents = new HashSet<>();
        for (A2AGraphEdge edge : edges) {
            includedAgents.add(edge.fromAgentId());
            includedAgents.add(edge.toAgentId());
        }

        int maxNodes = Math.max(1, properties.getOfflineScan().getGraph().getMaxNodes());
        List<A2AGraphNode> nodes = nodeAcc.values().stream()
                .filter(node -> includedAgents.isEmpty() || includedAgents.contains(node.agentId))
                .sorted(Comparator.comparingInt((NodeAccumulator node) -> node.inDegree + node.outDegree).reversed())
                .limit(maxNodes)
                .map(node -> new A2AGraphNode(
                        node.agentId,
                        node.inDegree,
                        node.outDegree,
                        Map.of("maxRiskScore", node.maxRiskScore)
                ))
                .toList();

        String graphId = "a2a-graph-" + Instant.now().toEpochMilli();
        return new A2AGraphSnapshot(graphId, Instant.now(), nodes, edges);
    }

    private boolean hasCycle(A2AGraphSnapshot snapshot) {
        Map<String, Set<String>> adjacency = new HashMap<>();
        for (A2AGraphEdge edge : snapshot.edges()) {
            adjacency.computeIfAbsent(edge.fromAgentId(), unused -> new HashSet<>()).add(edge.toAgentId());
        }

        Set<String> visited = new HashSet<>();
        Set<String> recursion = new HashSet<>();
        for (A2AGraphNode node : snapshot.nodes()) {
            if (dfsHasCycle(node.agentId(), adjacency, visited, recursion)) {
                return true;
            }
        }
        return false;
    }

    private boolean dfsHasCycle(String current,
                                Map<String, Set<String>> adjacency,
                                Set<String> visited,
                                Set<String> recursion) {
        if (recursion.contains(current)) {
            return true;
        }
        if (visited.contains(current)) {
            return false;
        }

        visited.add(current);
        recursion.add(current);
        for (String next : adjacency.getOrDefault(current, Set.of())) {
            if (dfsHasCycle(next, adjacency, visited, recursion)) {
                return true;
            }
        }
        recursion.remove(current);
        return false;
    }

    private int aggregateRisk(List<ScanFinding> findings) {
        if (findings.isEmpty()) {
            return 0;
        }
        int max = findings.stream().mapToInt(ScanFinding::riskScore).max().orElse(0);
        int highCount = (int) findings.stream().filter(finding -> finding.riskScore() >= 70).count();
        return Math.min(100, max + Math.min(20, highCount * 3));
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
                riskScore,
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

    private int intValue(Object value, int defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(value.toString());
        } catch (Exception exception) {
            return defaultValue;
        }
    }

    private String stringValue(Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString();
        return text.isBlank() ? null : text;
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

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value == null ? "" : value;
        }
        return value.substring(0, max) + "...";
    }

    private static final class NodeAccumulator {
        private final String agentId;
        private int inDegree;
        private int outDegree;
        private int maxRiskScore;

        private NodeAccumulator(String agentId) {
            this.agentId = agentId;
        }
    }

    private static final class EdgeAccumulator {
        private final String fromAgentId;
        private final String toAgentId;
        private final String intent;
        private long count;
        private int maxRiskScore;

        private EdgeAccumulator(String fromAgentId, String toAgentId, String intent) {
            this.fromAgentId = fromAgentId;
            this.toAgentId = toAgentId;
            this.intent = intent;
        }
    }
}
