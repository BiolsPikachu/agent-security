package com.agentsecurity.start.plugin.builtin;

import com.agentsecurity.start.plugin.PlatformAdapterPlugin;

import java.util.Map;
import java.util.Set;

public class OpenAiCompatibleAdapterPlugin implements PlatformAdapterPlugin {

    @Override
    public String pluginId() {
        return "adapter-openai-compatible";
    }

    @Override
    public String displayName() {
        return "OpenAI Compatible Adapter";
    }

    @Override
    public String description() {
        return "通用 OpenAI 兼容协议接入";
    }

    @Override
    public Set<String> supportedPlatforms() {
        return Set.of("generic", "openai-compatible", "langchain", "langgraph", "custom-rest");
    }

    @Override
    public Map<String, Object> integrationSpec() {
        return Map.of(
                "modelEndpoint", "/v1/chat/completions",
                "toolEndpoint", "/v1/tools/{toolName}/invoke",
                "skillEndpoint", "/v1/skills/{skillId}/invoke",
                "a2aSignEndpoint", "/v1/a2a/sign",
                "a2aRelayEndpoint", "/v1/a2a/messages"
        );
    }

    @Override
    public int order() {
        return 20;
    }
}
