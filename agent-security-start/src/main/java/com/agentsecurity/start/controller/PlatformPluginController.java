package com.agentsecurity.start.controller;

import com.agentsecurity.common.scan.ScanReport;
import com.agentsecurity.start.dto.platform.GenericPluginScanRequest;
import com.agentsecurity.start.dto.platform.RemediationSuggestRequest;
import com.agentsecurity.start.dto.platform.UniversalDynamicScanRequest;
import com.agentsecurity.start.dto.platform.UniversalStaticScanRequest;
import com.agentsecurity.start.plugin.PlatformPluginRegistry;
import com.agentsecurity.start.plugin.PlatformPluginType;
import com.agentsecurity.start.plugin.PluginDescriptor;
import com.agentsecurity.start.plugin.PluginScanContext;
import com.agentsecurity.start.plugin.PlatformAdapterPlugin;
import com.agentsecurity.start.plugin.ScannerPlugin;
import com.agentsecurity.start.security.ApiKeyAuthService;
import com.agentsecurity.storage.api.ScanReportStore;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/v1/platform")
public class PlatformPluginController {

    private final ApiKeyAuthService apiKeyAuthService;
    private final PlatformPluginRegistry pluginRegistry;
    private final ScanReportStore scanReportStore;
    private final ObjectMapper objectMapper;

    public PlatformPluginController(ApiKeyAuthService apiKeyAuthService,
                                    PlatformPluginRegistry pluginRegistry,
                                    ScanReportStore scanReportStore,
                                    ObjectMapper objectMapper) {
        this.apiKeyAuthService = apiKeyAuthService;
        this.pluginRegistry = pluginRegistry;
        this.scanReportStore = scanReportStore;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/plugins")
    public ResponseEntity<Map<String, Object>> plugins(@RequestParam(required = false) String type,
                                                        HttpServletRequest request) {
        apiKeyAuthService.assertAuthorized(request);

        List<PluginDescriptor> list;
        if (type == null || type.isBlank()) {
            list = pluginRegistry.listAll();
        } else {
            PlatformPluginType pluginType = PlatformPluginType.valueOf(type.trim().toUpperCase(Locale.ROOT));
            list = pluginRegistry.listByType(pluginType);
        }

        return ResponseEntity.ok(Map.of(
                "count", list.size(),
                "plugins", list
        ));
    }

    @GetMapping("/adapters")
    public ResponseEntity<Map<String, Object>> adapters(@RequestParam(required = false) String platform,
                                                         HttpServletRequest request) {
        apiKeyAuthService.assertAuthorized(request);

        List<Map<String, Object>> adapters = pluginRegistry.adapters().stream()
                .filter(adapter -> platform == null || platform.isBlank()
                        || adapter.supportedPlatforms().contains(platform.trim().toLowerCase(Locale.ROOT)))
                .map(this::toAdapterView)
                .toList();

        return ResponseEntity.ok(Map.of(
                "count", adapters.size(),
                "adapters", adapters
        ));
    }

    @PostMapping("/scan/static")
    public ResponseEntity<ScanReport> staticScan(@RequestBody UniversalStaticScanRequest request,
                                                  HttpServletRequest servletRequest) {
        apiKeyAuthService.assertAuthorized(servletRequest);
        ScannerPlugin scanner = pluginRegistry.scanner("scanner-static-assets")
                .orElseThrow(() -> new IllegalArgumentException("scanner-static-assets plugin not found"));

        PluginScanContext context = new PluginScanContext(
                request.tenantId(),
                request.platformType(),
                request.appId(),
                toMap(request)
        );
        return ResponseEntity.ok(scanner.scan(context));
    }

    @PostMapping("/scan/dynamic")
    public ResponseEntity<ScanReport> dynamicScan(@RequestBody UniversalDynamicScanRequest request,
                                                   HttpServletRequest servletRequest) {
        apiKeyAuthService.assertAuthorized(servletRequest);
        ScannerPlugin scanner = pluginRegistry.scanner("scanner-dynamic-runtime")
                .orElseThrow(() -> new IllegalArgumentException("scanner-dynamic-runtime plugin not found"));

        PluginScanContext context = new PluginScanContext(
                request.tenantId(),
                request.platformType(),
                request.appId(),
                toMap(request)
        );
        return ResponseEntity.ok(scanner.scan(context));
    }

    @PostMapping("/scan/{pluginId}")
    public ResponseEntity<ScanReport> scanByPlugin(@PathVariable String pluginId,
                                                    @RequestBody GenericPluginScanRequest request,
                                                    HttpServletRequest servletRequest) {
        apiKeyAuthService.assertAuthorized(servletRequest);
        ScannerPlugin scanner = pluginRegistry.scanner(pluginId)
                .orElseThrow(() -> new IllegalArgumentException("scanner plugin not found: " + pluginId));

        PluginScanContext context = new PluginScanContext(
                request.tenantId(),
                request.platformType(),
                request.appId(),
                request.payload()
        );
        return ResponseEntity.ok(scanner.scan(context));
    }

    @PostMapping("/remediation/suggest")
    public ResponseEntity<Map<String, Object>> remediation(@RequestBody RemediationSuggestRequest request,
                                                           HttpServletRequest servletRequest) {
        apiKeyAuthService.assertAuthorized(servletRequest);

        String pluginId = request.pluginId() == null || request.pluginId().isBlank()
                ? "remediation-baseline-hardening"
                : request.pluginId();

        ScanReport report = resolveReport(request);
        Map<String, Object> suggestions = pluginRegistry.remediation(pluginId)
                .orElseThrow(() -> new IllegalArgumentException("remediation plugin not found: " + pluginId))
                .suggest(report, request.options());
        return ResponseEntity.ok(suggestions);
    }

    private ScanReport resolveReport(RemediationSuggestRequest request) {
        if (request.inlineReport() != null) {
            return request.inlineReport();
        }
        if (request.reportId() == null || request.reportId().isBlank()) {
            throw new IllegalArgumentException("reportId or inlineReport is required");
        }
        return scanReportStore.findByReportId(request.reportId())
                .orElseThrow(() -> new IllegalArgumentException("scan report not found: " + request.reportId()));
    }

    private Map<String, Object> toAdapterView(PlatformAdapterPlugin adapter) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("pluginId", adapter.pluginId());
        view.put("displayName", adapter.displayName());
        view.put("description", adapter.description());
        view.put("supportedPlatforms", adapter.supportedPlatforms());
        view.put("integrationSpec", adapter.integrationSpec());
        return view;
    }

    private Map<String, Object> toMap(Object value) {
        return objectMapper.convertValue(value, new TypeReference<>() {
        });
    }
}
