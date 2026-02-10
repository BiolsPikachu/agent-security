package com.agentsecurity.start.controller;

import com.agentsecurity.start.dto.tool.ToolDefinitionUpsertRequest;
import com.agentsecurity.start.security.ApiKeyAuthService;
import com.agentsecurity.start.service.ToolDefinitionManagementService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/v1/tools/definitions")
public class ToolDefinitionController {

    private final ApiKeyAuthService apiKeyAuthService;
    private final ToolDefinitionManagementService toolDefinitionManagementService;

    public ToolDefinitionController(ApiKeyAuthService apiKeyAuthService,
                                    ToolDefinitionManagementService toolDefinitionManagementService) {
        this.apiKeyAuthService = apiKeyAuthService;
        this.toolDefinitionManagementService = toolDefinitionManagementService;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> list(HttpServletRequest request) {
        apiKeyAuthService.assertAuthorized(request);
        return ResponseEntity.ok(Map.of("definitions", toolDefinitionManagementService.listAll()));
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> upsert(@Valid @RequestBody ToolDefinitionUpsertRequest request,
                                                       HttpServletRequest servletRequest) {
        apiKeyAuthService.assertAuthorized(servletRequest);
        toolDefinitionManagementService.upsert(request);
        return ResponseEntity.ok(Map.of("updated", true, "name", request.name()));
    }
}
