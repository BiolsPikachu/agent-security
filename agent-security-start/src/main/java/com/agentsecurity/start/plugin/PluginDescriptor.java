package com.agentsecurity.start.plugin;

public record PluginDescriptor(
        String pluginId,
        String displayName,
        PlatformPluginType pluginType,
        String description,
        String version,
        int order
) {
}
