package com.agentsecurity.start.plugin.builtin;

import com.agentsecurity.start.plugin.PlatformAdapterPlugin;

import java.util.Map;
import java.util.Set;

public class DifyPlatformAdapterPlugin implements PlatformAdapterPlugin {

    @Override
    public String pluginId() {
        return "adapter-dify";
    }

    @Override
    public String displayName() {
        return "Dify Adapter";
    }

    @Override
    public String description() {
        return "Dify 平台接入规范与网关映射";
    }

    @Override
    public Set<String> supportedPlatforms() {
        return Set.of("dify");
    }

    @Override
    public Map<String, Object> integrationSpec() {
        return Map.of(
                "modelBaseUrl", "/v1",
                "modelEndpoint", "/v1/chat/completions",
                "toolEndpoint", "/platform/dify/tools/{toolName}",
                "skillEndpoint", "/platform/dify/skills/{skillId}/invoke",
                "headers", Set.of("x-trace-id", "x-tenant-id", "x-agent-id", "x-session-id", "x-user-id")
        );
    }

    @Override
    public int order() {
        return 10;
    }
}
