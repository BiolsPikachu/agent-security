package com.agentsecurity.start;

import com.agentsecurity.common.audit.AuditEvent;
import com.agentsecurity.common.audit.AuditEventType;
import com.agentsecurity.common.kb.KnowledgeChunk;
import com.agentsecurity.common.kb.KnowledgeChunkStatus;
import com.agentsecurity.common.policy.RiskLevel;
import com.agentsecurity.common.scan.ScanReport;
import com.agentsecurity.common.scan.ScanTargetType;
import com.agentsecurity.common.skill.SkillDefinition;
import com.agentsecurity.start.config.properties.GatewayRuntimeProperties;
import com.agentsecurity.start.service.scan.NoopA2AGraphSink;
import com.agentsecurity.start.service.scan.OfflineScanService;
import com.agentsecurity.storage.memory.InMemoryAuditEventStore;
import com.agentsecurity.storage.memory.InMemoryKnowledgeChunkStore;
import com.agentsecurity.storage.memory.InMemoryScanReportStore;
import com.agentsecurity.storage.memory.InMemorySkillDefinitionStore;
import com.agentsecurity.storage.memory.InMemoryToolDefinitionStore;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

class OfflineScanServiceTest {

    @Test
    void shouldGenerateFindingsAcrossCoreDomains() {
        GatewayRuntimeProperties properties = new GatewayRuntimeProperties();
        properties.getStorage().setMode("memory");

        InMemoryToolDefinitionStore toolStore = new InMemoryToolDefinitionStore();
        InMemorySkillDefinitionStore skillStore = new InMemorySkillDefinitionStore();
        InMemoryKnowledgeChunkStore knowledgeChunkStore = new InMemoryKnowledgeChunkStore();
        InMemoryAuditEventStore auditEventStore = new InMemoryAuditEventStore();
        InMemoryScanReportStore scanReportStore = new InMemoryScanReportStore();

        skillStore.upsert(new SkillDefinition(
                "high-risk-skill",
                "high-risk-skill",
                "dangerous skill",
                RiskLevel.HIGH,
                Set.of(),
                List.of("db.query"),
                Set.of("sql"),
                Map.of(),
                false,
                3000
        ));

        knowledgeChunkStore.upsert(new KnowledgeChunk(
                "chunk-1",
                "doc-1",
                "v1",
                "poisoned content",
                "tester",
                Instant.now(),
                KnowledgeChunkStatus.QUARANTINED,
                92,
                "prompt injection",
                Map.of("source", "unit-test")
        ));

        auditEventStore.append(AuditEvent.of(
                "trace-a2a",
                AuditEventType.A2A_REQUEST,
                "a2a-gateway",
                Map.of(
                        "fromAgentId", "agent-a",
                        "toAgentId", "agent-b",
                        "intent", "execute_tool",
                        "riskScore", 88
                )
        ));
        auditEventStore.append(AuditEvent.of(
                "trace-mcp",
                AuditEventType.MCP_SCAN,
                "mcp-security",
                Map.of(
                        "scanType", "runtime",
                        "decision", "BLOCK",
                        "totalRiskScore", 91,
                        "findingCount", 2
                )
        ));

        OfflineScanService service = new OfflineScanService(
                properties,
                toolStore,
                skillStore,
                knowledgeChunkStore,
                auditEventStore,
                scanReportStore,
                new NoopA2AGraphSink()
        );

        ScanReport report = service.runFullScan("tenant-a", "unit-test");

        Assertions.assertTrue(report.totalRiskScore() >= 80);
        Assertions.assertTrue(report.findings().stream().anyMatch(f -> f.targetType() == ScanTargetType.APP));
        Assertions.assertTrue(report.findings().stream().anyMatch(f -> f.targetType() == ScanTargetType.SKILL));
        Assertions.assertTrue(report.findings().stream().anyMatch(f -> f.targetType() == ScanTargetType.KB));
        Assertions.assertTrue(report.findings().stream().anyMatch(f -> f.targetType() == ScanTargetType.A2A));
        Assertions.assertTrue(report.findings().stream().anyMatch(f -> f.targetType() == ScanTargetType.MCP));

        Assertions.assertFalse(service.latestGraph().edges().isEmpty());
        Assertions.assertFalse(scanReportStore.listRecent(10).isEmpty());
    }
}
