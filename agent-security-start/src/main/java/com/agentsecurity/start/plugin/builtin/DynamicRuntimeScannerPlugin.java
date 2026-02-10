package com.agentsecurity.start.plugin.builtin;

import com.agentsecurity.common.scan.ScanReport;
import com.agentsecurity.start.dto.platform.UniversalDynamicScanRequest;
import com.agentsecurity.start.plugin.PluginScanContext;
import com.agentsecurity.start.plugin.ScannerPlugin;
import com.agentsecurity.start.service.platform.UniversalPlatformScanService;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;

public class DynamicRuntimeScannerPlugin implements ScannerPlugin {

    private final UniversalPlatformScanService scanService;
    private final ObjectMapper objectMapper;

    public DynamicRuntimeScannerPlugin(UniversalPlatformScanService scanService,
                                       ObjectMapper objectMapper) {
        this.scanService = scanService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String pluginId() {
        return "scanner-dynamic-runtime";
    }

    @Override
    public String displayName() {
        return "Dynamic Runtime Scanner";
    }

    @Override
    public String description() {
        return "动态扫描运行时风险（输入/输出/Tool/A2A/MCP）";
    }

    @Override
    public String scanMode() {
        return "dynamic";
    }

    @Override
    public ScanReport scan(PluginScanContext context) {
        Map<String, Object> payload = new LinkedHashMap<>(context.payload());
        payload.putIfAbsent("tenantId", context.tenantId());
        payload.putIfAbsent("platformType", context.platformType());
        payload.putIfAbsent("appId", context.appId());
        UniversalDynamicScanRequest request = objectMapper.convertValue(payload, UniversalDynamicScanRequest.class);
        return scanService.scanDynamic(request);
    }

    @Override
    public int order() {
        return 40;
    }
}
