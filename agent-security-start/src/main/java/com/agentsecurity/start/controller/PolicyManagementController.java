package com.agentsecurity.start.controller;

import com.agentsecurity.start.dto.policy.CreateKeywordBlockRuleRequest;
import com.agentsecurity.start.dto.policy.CreateRegexMaskRuleRequest;
import com.agentsecurity.start.service.PolicyRuleManagementService;
import com.agentsecurity.start.security.ApiKeyAuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/v1/policy")
public class PolicyManagementController {

    private final ApiKeyAuthService apiKeyAuthService;
    private final PolicyRuleManagementService policyRuleManagementService;

    public PolicyManagementController(ApiKeyAuthService apiKeyAuthService,
                                      PolicyRuleManagementService policyRuleManagementService) {
        this.apiKeyAuthService = apiKeyAuthService;
        this.policyRuleManagementService = policyRuleManagementService;
    }

    @GetMapping("/rules")
    public ResponseEntity<Map<String, Object>> listRules(HttpServletRequest request) {
        apiKeyAuthService.assertAuthorized(request);
        return ResponseEntity.ok(Map.of(
                "rules", policyRuleManagementService.listRules(),
                "supportedPhases", policyRuleManagementService.supportedPhases()
        ));
    }

    @PostMapping("/rules/keyword-block")
    public ResponseEntity<Map<String, Object>> createKeywordBlockRule(@Valid @RequestBody CreateKeywordBlockRuleRequest request,
                                                                       HttpServletRequest servletRequest) {
        apiKeyAuthService.assertAuthorized(servletRequest);
        String ruleName = policyRuleManagementService.createKeywordBlockRule(request);
        return ResponseEntity.ok(Map.of("created", true, "ruleName", ruleName));
    }

    @PostMapping("/rules/regex-mask")
    public ResponseEntity<Map<String, Object>> createRegexMaskRule(@Valid @RequestBody CreateRegexMaskRuleRequest request,
                                                                    HttpServletRequest servletRequest) {
        apiKeyAuthService.assertAuthorized(servletRequest);
        String ruleName = policyRuleManagementService.createRegexMaskRule(request);
        return ResponseEntity.ok(Map.of("created", true, "ruleName", ruleName));
    }

    @DeleteMapping("/rules/{ruleName}")
    public ResponseEntity<Map<String, Object>> deleteRule(@PathVariable String ruleName,
                                                           HttpServletRequest request) {
        apiKeyAuthService.assertAuthorized(request);
        boolean removed = policyRuleManagementService.removeDynamicRule(ruleName);
        return ResponseEntity.ok(Map.of("removed", removed, "ruleName", ruleName));
    }
}
