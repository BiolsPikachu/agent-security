package com.agentsecurity.start.service;

import com.agentsecurity.common.policy.PolicyPhase;
import com.agentsecurity.policy.chain.PolicyRuleRegistry;
import com.agentsecurity.policy.rule.DynamicKeywordBlockRule;
import com.agentsecurity.policy.rule.DynamicRegexMaskRule;
import com.agentsecurity.policy.rule.PolicyRule;
import com.agentsecurity.start.dto.policy.CreateKeywordBlockRuleRequest;
import com.agentsecurity.start.dto.policy.CreateRegexMaskRuleRequest;
import com.agentsecurity.start.dto.policy.PolicyRuleSummaryDto;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PolicyRuleManagementService {

    private final PolicyRuleRegistry policyRuleRegistry;
    private final Set<String> dynamicRuleNames = ConcurrentHashMap.newKeySet();

    public PolicyRuleManagementService(PolicyRuleRegistry policyRuleRegistry) {
        this.policyRuleRegistry = policyRuleRegistry;
    }

    public List<PolicyRuleSummaryDto> listRules() {
        return policyRuleRegistry.snapshot().stream()
                .map(this::toSummary)
                .toList();
    }

    public String createKeywordBlockRule(CreateKeywordBlockRuleRequest request) {
        String name = normalizedName(request.name(), "keyword-block");
        DynamicKeywordBlockRule rule = new DynamicKeywordBlockRule(
                name,
                request.priority() == null ? 100 : request.priority(),
                request.riskScore() == null ? 90 : request.riskScore(),
                request.reason(),
                toPhases(
                        request.phases(),
                        EnumSet.of(
                                PolicyPhase.INPUT,
                                PolicyPhase.PRE_A2A,
                                PolicyPhase.POST_A2A,
                                PolicyPhase.MODEL_REQUEST,
                                PolicyPhase.MODEL_RESPONSE,
                                PolicyPhase.PRE_SKILL,
                                PolicyPhase.POST_SKILL,
                                PolicyPhase.TOOL_RESPONSE,
                                PolicyPhase.KB_INGEST,
                                PolicyPhase.KB_RETRIEVE,
                                PolicyPhase.MCP_SCHEMA_SCAN,
                                PolicyPhase.MCP_RUNTIME_SCAN,
                                PolicyPhase.OUTPUT
                        )
                ),
                request.keywords()
        );
        policyRuleRegistry.register(rule);
        dynamicRuleNames.add(rule.name());
        return rule.name();
    }

    public String createRegexMaskRule(CreateRegexMaskRuleRequest request) {
        String name = normalizedName(request.name(), "regex-mask");
        DynamicRegexMaskRule rule = new DynamicRegexMaskRule(
                name,
                request.priority() == null ? 110 : request.priority(),
                request.riskScore() == null ? 70 : request.riskScore(),
                request.reason(),
                toPhases(
                        request.phases(),
                        EnumSet.of(
                                PolicyPhase.PRE_A2A,
                                PolicyPhase.POST_A2A,
                                PolicyPhase.MODEL_REQUEST,
                                PolicyPhase.MODEL_RESPONSE,
                                PolicyPhase.PRE_SKILL,
                                PolicyPhase.POST_SKILL,
                                PolicyPhase.TOOL_RESPONSE,
                                PolicyPhase.KB_INGEST,
                                PolicyPhase.KB_RETRIEVE,
                                PolicyPhase.MCP_RUNTIME_SCAN,
                                PolicyPhase.OUTPUT
                        )
                ),
                request.regexList()
        );
        policyRuleRegistry.register(rule);
        dynamicRuleNames.add(rule.name());
        return rule.name();
    }

    public boolean removeDynamicRule(String ruleName) {
        if (!dynamicRuleNames.contains(ruleName)) {
            return false;
        }
        boolean removed = policyRuleRegistry.removeByName(ruleName);
        if (removed) {
            dynamicRuleNames.remove(ruleName);
        }
        return removed;
    }

    private PolicyRuleSummaryDto toSummary(PolicyRule rule) {
        List<String> notes = new ArrayList<>();
        notes.add("priority=" + rule.priority());
        notes.add("class=" + rule.getClass().getSimpleName());
        return new PolicyRuleSummaryDto(
                rule.name(),
                rule.priority(),
                rule.getClass().getSimpleName(),
                dynamicRuleNames.contains(rule.name()),
                notes
        );
    }

    private String normalizedName(String inputName, String prefix) {
        if (inputName != null && !inputName.isBlank()) {
            return inputName.trim();
        }
        return "dynamic-" + prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private Set<PolicyPhase> toPhases(List<String> inputPhases, Set<PolicyPhase> defaultPhases) {
        if (inputPhases == null || inputPhases.isEmpty()) {
            return defaultPhases;
        }

        Set<PolicyPhase> phases = new HashSet<>();
        for (String phaseName : inputPhases) {
            if (phaseName == null || phaseName.isBlank()) {
                continue;
            }
            phases.add(PolicyPhase.valueOf(phaseName.trim().toUpperCase(Locale.ROOT)));
        }
        return phases.isEmpty() ? defaultPhases : phases;
    }

    public List<String> supportedPhases() {
        return Arrays.stream(PolicyPhase.values()).map(Enum::name).toList();
    }
}
