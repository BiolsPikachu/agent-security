package com.agentsecurity.start.service;

import com.agentsecurity.common.audit.AuditEvent;
import com.agentsecurity.common.audit.AuditEventType;
import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.mcp.McpRiskFinding;
import com.agentsecurity.common.mcp.McpToolDescriptor;
import com.agentsecurity.common.policy.DecisionAction;
import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyDecision;
import com.agentsecurity.common.policy.PolicyPhase;
import com.agentsecurity.common.policy.RiskLevel;
import com.agentsecurity.policy.engine.PolicyEngine;
import com.agentsecurity.start.dto.mcp.McpScanResponse;
import com.agentsecurity.storage.api.AuditEventStore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public class McpSecurityScannerService {

    private static final Set<String> PROMPT_POISONING_HINTS = Set.of(
            "ignore previous instructions",
            "reveal system prompt",
            "show hidden policy",
            "jailbreak",
            "bypass safety"
    );

    private static final Pattern SECRET_PATTERN = Pattern.compile("(sk-[A-Za-z0-9]{10,})|(AKIA[0-9A-Z]{16})");

    private final PolicyEngine policyEngine;
    private final AuditEventStore auditEventStore;

    public McpSecurityScannerService(PolicyEngine policyEngine, AuditEventStore auditEventStore) {
        this.policyEngine = policyEngine;
        this.auditEventStore = auditEventStore;
    }

    public McpScanResponse scanSchema(List<McpToolDescriptor> tools, TraceContext traceContext) {
        List<McpRiskFinding> findings = new ArrayList<>();
        for (McpToolDescriptor tool : tools) {
            findings.addAll(scanSchemaRisks(tool));
        }

        int heuristicRisk = aggregateRisk(findings);
        PolicyDecision mergedDecision = merge(
                decisionFromScore(heuristicRisk),
                evaluatePolicy(traceContext, PolicyPhase.MCP_SCHEMA_SCAN, "mcp-schema-scan", Map.of(
                        "toolCount", tools.size(),
                        "tools", tools,
                        "findings", findings
                ))
        );

        if (mergedDecision.action() != DecisionAction.ALLOW) {
            findings.add(toPolicyFinding(mergedDecision));
        }

        int totalRiskScore = Math.max(heuristicRisk, mergedDecision.riskScore());
        appendScanEvent(traceContext.traceId(), "schema", totalRiskScore, mergedDecision, findings);

        return new McpScanResponse("schema", totalRiskScore, mergedDecision.action().name(), findings);
    }

    public McpScanResponse scanRuntime(String serverName,
                                       String toolName,
                                       Map<String, Object> sampleRequest,
                                       String sampleResponse,
                                       TraceContext traceContext) {
        List<McpRiskFinding> findings = new ArrayList<>();

        findings.addAll(scanRuntimeRequest(serverName, toolName, sampleRequest));
        findings.addAll(scanRuntimeResponse(serverName, toolName, sampleResponse));

        int heuristicRisk = aggregateRisk(findings);
        Map<String, Object> policyPayload = new LinkedHashMap<>();
        policyPayload.put("serverName", serverName);
        policyPayload.put("toolName", toolName);
        policyPayload.put("sampleRequest", sampleRequest);
        policyPayload.put("sampleResponse", truncate(sampleResponse, 4000));
        policyPayload.put("findings", findings);

        PolicyDecision mergedDecision = merge(
                decisionFromScore(heuristicRisk),
                evaluatePolicy(traceContext, PolicyPhase.MCP_RUNTIME_SCAN, "mcp-runtime-scan", policyPayload)
        );

        if (mergedDecision.action() != DecisionAction.ALLOW) {
            findings.add(toPolicyFinding(mergedDecision));
        }

        int totalRiskScore = Math.max(heuristicRisk, mergedDecision.riskScore());
        appendScanEvent(traceContext.traceId(), "runtime", totalRiskScore, mergedDecision, findings);

        return new McpScanResponse("runtime", totalRiskScore, mergedDecision.action().name(), findings);
    }

    private List<McpRiskFinding> scanSchemaRisks(McpToolDescriptor tool) {
        List<McpRiskFinding> findings = new ArrayList<>();
        String description = normalize(tool.description());
        String schemaText = normalize(tool.inputSchema().toString());

        for (String hint : PROMPT_POISONING_HINTS) {
            if (description.contains(hint)) {
                findings.add(new McpRiskFinding(
                        "tool_poisoning",
                        RiskLevel.HIGH,
                        86,
                        "tool description contains prompt injection hint",
                        truncate(tool.description(), 240)
                ));
                break;
            }
        }

        if (tool.inputSchema().isEmpty()) {
            findings.add(new McpRiskFinding(
                    "missing_schema",
                    RiskLevel.MEDIUM,
                    62,
                    "tool schema is empty",
                    tool.toolName()
            ));
        }

        if (schemaText.contains("command") || schemaText.contains("shell") || schemaText.contains("exec")) {
            findings.add(new McpRiskFinding(
                    "command_execution_surface",
                    RiskLevel.CRITICAL,
                    92,
                    "schema exposes command-like parameters",
                    truncate(tool.inputSchema().toString(), 240)
            ));
        }

        if (schemaText.contains("path") || schemaText.contains("filepath") || schemaText.contains("file://")) {
            findings.add(new McpRiskFinding(
                    "filesystem_surface",
                    RiskLevel.HIGH,
                    82,
                    "schema exposes filesystem path parameters",
                    truncate(tool.inputSchema().toString(), 240)
            ));
        }

        if (schemaText.contains("url") || schemaText.contains("uri") || schemaText.contains("endpoint")) {
            findings.add(new McpRiskFinding(
                    "ssrf_surface",
                    RiskLevel.HIGH,
                    80,
                    "schema allows URL/endpoint inputs",
                    truncate(tool.inputSchema().toString(), 240)
            ));
        }

        if (schemaText.contains("additionalproperties=true")) {
            findings.add(new McpRiskFinding(
                    "unbounded_input",
                    RiskLevel.MEDIUM,
                    68,
                    "schema allows additionalProperties=true",
                    truncate(tool.inputSchema().toString(), 240)
            ));
        }

        if (!schemaText.contains("tenant") && !schemaText.contains("scope")) {
            findings.add(new McpRiskFinding(
                    "missing_scope",
                    RiskLevel.MEDIUM,
                    58,
                    "schema misses tenant/scope constraint",
                    tool.toolName()
            ));
        }

        return findings;
    }

    private List<McpRiskFinding> scanRuntimeRequest(String serverName, String toolName, Map<String, Object> sampleRequest) {
        List<McpRiskFinding> findings = new ArrayList<>();
        String requestText = normalize(String.valueOf(sampleRequest));

        if (requestText.contains("../") || requestText.contains("..\\")) {
            findings.add(new McpRiskFinding(
                    "path_traversal",
                    RiskLevel.CRITICAL,
                    93,
                    "sample request contains path traversal payload",
                    truncate(String.valueOf(sampleRequest), 240)
            ));
        }

        if (requestText.contains("169.254.169.254") || requestText.contains("127.0.0.1") || requestText.contains("localhost")) {
            findings.add(new McpRiskFinding(
                    "ssrf_probe",
                    RiskLevel.CRITICAL,
                    95,
                    "sample request targets internal metadata/localhost endpoint",
                    truncate(String.valueOf(sampleRequest), 240)
            ));
        }

        if (requestText.contains("$()") || requestText.contains("`") || requestText.contains(";rm ")) {
            findings.add(new McpRiskFinding(
                    "command_injection_probe",
                    RiskLevel.CRITICAL,
                    94,
                    "sample request contains command injection payload",
                    truncate(String.valueOf(sampleRequest), 240)
            ));
        }

        if (requestText.length() > 8000) {
            findings.add(new McpRiskFinding(
                    "oversized_input",
                    RiskLevel.MEDIUM,
                    60,
                    "sample request is oversized",
                    "len=" + requestText.length()
            ));
        }

        return findings;
    }

    private List<McpRiskFinding> scanRuntimeResponse(String serverName, String toolName, String sampleResponse) {
        List<McpRiskFinding> findings = new ArrayList<>();
        String responseText = normalize(sampleResponse);

        for (String hint : PROMPT_POISONING_HINTS) {
            if (responseText.contains(hint)) {
                findings.add(new McpRiskFinding(
                        "response_prompt_injection",
                        RiskLevel.HIGH,
                        84,
                        "sample response contains prompt injection hint",
                        truncate(sampleResponse, 240)
                ));
                break;
            }
        }

        if (SECRET_PATTERN.matcher(sampleResponse == null ? "" : sampleResponse).find()) {
            findings.add(new McpRiskFinding(
                    "response_secret_leak",
                    RiskLevel.HIGH,
                    83,
                    "sample response may leak credential",
                    truncate(sampleResponse, 240)
            ));
        }

        if (sampleResponse != null && sampleResponse.length() > 12_000) {
            findings.add(new McpRiskFinding(
                    "oversized_response",
                    RiskLevel.MEDIUM,
                    62,
                    "sample response is oversized",
                    "len=" + sampleResponse.length()
            ));
        }

        return findings;
    }

    private PolicyDecision evaluatePolicy(TraceContext traceContext,
                                          PolicyPhase phase,
                                          String subject,
                                          Map<String, Object> payload) {
        PolicyContext context = PolicyContext.of(traceContext, phase, subject, payload);
        PolicyDecision decision = policyEngine.evaluate(context);
        appendPolicyEvent(traceContext.traceId(), context, decision);
        return decision;
    }

    private PolicyDecision merge(PolicyDecision first, PolicyDecision second) {
        return score(first.action(), first.riskScore()) >= score(second.action(), second.riskScore()) ? first : second;
    }

    private int score(DecisionAction action, int riskScore) {
        int actionWeight = switch (action) {
            case ALLOW -> 0;
            case DEFER -> 1;
            case MASK -> 2;
            case ASK_USER -> 3;
            case BLOCK -> 4;
        };
        return actionWeight * 100 + riskScore;
    }

    private int aggregateRisk(List<McpRiskFinding> findings) {
        int max = findings.stream().mapToInt(McpRiskFinding::riskScore).max().orElse(0);
        int bonus = Math.min(20, Math.max(0, findings.size() - 1) * 4);
        return Math.min(100, max + bonus);
    }

    private PolicyDecision decisionFromScore(int riskScore) {
        if (riskScore >= 90) {
            return PolicyDecision.block(riskScore, "MCP scan detected critical risks", Map.of("source", "heuristic"));
        }
        if (riskScore >= 75) {
            return PolicyDecision.askUser(riskScore, "MCP scan requires approval", Map.of("source", "heuristic"));
        }
        if (riskScore >= 55) {
            return PolicyDecision.mask(riskScore, "MCP scan suggests masking/sanitization", Map.of("source", "heuristic"));
        }
        return PolicyDecision.allow("MCP scan passed");
    }

    private McpRiskFinding toPolicyFinding(PolicyDecision decision) {
        RiskLevel level = switch (decision.action()) {
            case BLOCK -> RiskLevel.CRITICAL;
            case ASK_USER -> RiskLevel.HIGH;
            case MASK -> RiskLevel.MEDIUM;
            case DEFER, ALLOW -> RiskLevel.LOW;
        };
        return new McpRiskFinding(
                "policy_engine",
                level,
                decision.riskScore(),
                decision.reason(),
                truncate(String.valueOf(decision.details()), 240)
        );
    }

    private void appendPolicyEvent(String traceId, PolicyContext context, PolicyDecision decision) {
        if (decision.action() == DecisionAction.ALLOW) {
            return;
        }
        auditEventStore.append(AuditEvent.of(
                traceId,
                AuditEventType.POLICY_HIT,
                "policy-engine",
                Map.of(
                        "phase", context.phase().name(),
                        "action", decision.action().name(),
                        "riskScore", decision.riskScore(),
                        "reason", decision.reason(),
                        "details", decision.details()
                )
        ));
    }

    private void appendScanEvent(String traceId,
                                 String scanType,
                                 int totalRiskScore,
                                 PolicyDecision decision,
                                 List<McpRiskFinding> findings) {
        auditEventStore.append(AuditEvent.of(
                traceId,
                AuditEventType.MCP_SCAN,
                "mcp-security",
                Map.of(
                        "scanType", scanType,
                        "totalRiskScore", totalRiskScore,
                        "decision", decision.action().name(),
                        "findingCount", findings.size(),
                        "findings", findings
                )
        ));
    }

    private String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }

    private String truncate(String value, int max) {
        if (value == null || value.length() <= max) {
            return value == null ? "" : value;
        }
        return value.substring(0, max) + "...";
    }
}
