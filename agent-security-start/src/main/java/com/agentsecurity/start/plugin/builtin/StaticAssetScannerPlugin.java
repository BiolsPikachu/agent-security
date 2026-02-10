package com.agentsecurity.start.plugin.builtin;

import com.agentsecurity.common.scan.ScanReport;
import com.agentsecurity.start.dto.platform.UniversalStaticScanRequest;
import com.agentsecurity.start.plugin.PluginScanContext;
import com.agentsecurity.start.plugin.ScannerPlugin;
import com.agentsecurity.start.service.platform.UniversalPlatformScanService;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;

public class StaticAssetScannerPlugin implements ScannerPlugin {

    private final UniversalPlatformScanService scanService;
    private final ObjectMapper objectMapper;

    public StaticAssetScannerPlugin(UniversalPlatformScanService scanService,
                                    ObjectMapper objectMapper) {
        this.scanService = scanService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String pluginId() {
        return "scanner-static-assets";
    }

    @Override
    public String displayName() {
        return "Static Asset Scanner";
    }

    @Override
    public String description() {
        return "静态扫描平台资产（Prompt/Tool/Skill/A2A/MCP/KB）";
    }

    @Override
    public String scanMode() {
        return "static";
    }

    @Override
    public ScanReport scan(PluginScanContext context) {
        Map<String, Object> payload = new LinkedHashMap<>(context.payload());
        payload.putIfAbsent("tenantId", context.tenantId());
        payload.putIfAbsent("platformType", context.platformType());
        payload.putIfAbsent("appId", context.appId());
        UniversalStaticScanRequest request = objectMapper.convertValue(payload, UniversalStaticScanRequest.class);
        return scanService.scanStatic(request);
    }

    @Override
    public int order() {
        return 30;
    }
}
