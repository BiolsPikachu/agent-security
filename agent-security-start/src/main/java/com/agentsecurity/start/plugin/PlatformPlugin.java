package com.agentsecurity.start.plugin;

public interface PlatformPlugin {

    String pluginId();

    String displayName();

    PlatformPluginType pluginType();

    String description();

    default String version() {
        return "1.0.0";
    }

    default int order() {
        return 100;
    }
}
