package com.agentsecurity.start.plugin.builtin;

import com.agentsecurity.common.scan.ScanFinding;
import com.agentsecurity.common.scan.ScanReport;
import com.agentsecurity.common.scan.ScanTargetType;
import com.agentsecurity.start.plugin.RemediationPlugin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class BaselineHardeningRemediationPlugin implements RemediationPlugin {

    @Override
    public String pluginId() {
        return "remediation-baseline-hardening";
    }

    @Override
    public String displayName() {
        return "Baseline Hardening";
    }

    @Override
    public String description() {
        return "根据扫描报告生成基础加固建议";
    }

    @Override
    public Map<String, Object> suggest(ScanReport report, Map<String, Object> options) {
        int limit = 20;
        if (options != null && options.get("limit") instanceof Number number) {
            limit = Math.max(1, Math.min(200, number.intValue()));
        }

        List<ScanFinding> sorted = report.findings().stream()
                .sorted(Comparator.comparingInt(ScanFinding::riskScore).reversed())
                .limit(limit)
                .toList();

        List<Map<String, Object>> actions = new ArrayList<>();
        for (ScanFinding finding : sorted) {
            actions.add(toAction(finding));
        }

        return Map.of(
                "pluginId", pluginId(),
                "reportId", report.reportId(),
                "tenantId", report.tenantId(),
                "riskScore", report.totalRiskScore(),
                "actionCount", actions.size(),
                "actions", actions
        );
    }

    private Map<String, Object> toAction(ScanFinding finding) {
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("targetType", finding.targetType().name());
        action.put("targetId", finding.targetId());
        action.put("riskScore", finding.riskScore());
        action.put("title", finding.title());

        switch (finding.targetType()) {
            case MCP -> {
                action.put("category", "mcp-hardening");
                action.put("recommendation", "下线高风险 MCP tool，增加参数白名单和响应清洗");
                action.put("operation", "disable-or-confirm-mcp-tool");
            }
            case A2A -> {
                action.put("category", "a2a-hardening");
                action.put("recommendation", "对高风险 intent 强制 BLOCK 或 ASK_USER，收紧 agent allowlist");
                action.put("operation", "tighten-a2a-policy");
            }
            case SKILL -> {
                action.put("category", "skill-hardening");
                action.put("recommendation", "设置 confirmRequired=true 并补齐 resourceScopes");
                action.put("operation", "patch-skill-definition");
            }
            case KB -> {
                action.put("category", "kb-hardening");
                action.put("recommendation", "隔离高风险 chunk，重新扫描并回溯影响 trace");
                action.put("operation", "quarantine-kb-chunk");
            }
            case APP, SYSTEM -> {
                action.put("category", "policy-hardening");
                action.put("recommendation", "新增策略规则并收紧鉴权范围（RBAC/ABAC）");
                action.put("operation", "apply-policy-patch");
            }
        }

        return action;
    }

    @Override
    public int order() {
        return 50;
    }
}
