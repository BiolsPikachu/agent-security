package com.agentsecurity.start.plugin;

import java.util.Map;
import java.util.Set;

public interface PlatformAdapterPlugin extends PlatformPlugin {

    @Override
    default PlatformPluginType pluginType() {
        return PlatformPluginType.ADAPTER;
    }

    Set<String> supportedPlatforms();

    Map<String, Object> integrationSpec();
}
