package com.agentsecurity.start.plugin;

import com.agentsecurity.common.scan.ScanReport;

import java.util.Map;

public interface RemediationPlugin extends PlatformPlugin {

    @Override
    default PlatformPluginType pluginType() {
        return PlatformPluginType.REMEDIATION;
    }

    Map<String, Object> suggest(ScanReport report, Map<String, Object> options);
}
