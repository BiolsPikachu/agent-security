package com.agentsecurity.start.plugin;

import com.agentsecurity.common.scan.ScanReport;

public interface ScannerPlugin extends PlatformPlugin {

    @Override
    default PlatformPluginType pluginType() {
        return PlatformPluginType.SCANNER;
    }

    String scanMode();

    ScanReport scan(PluginScanContext context);
}
