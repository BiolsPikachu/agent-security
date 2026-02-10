package com.agentsecurity.tool.client;

import com.agentsecurity.common.tool.ToolDefinition;
import com.agentsecurity.common.tool.ToolInvocationRequest;
import com.agentsecurity.common.tool.ToolInvocationResponse;

import java.time.Instant;
import java.util.Map;

public class MockToolProviderClient implements ToolProviderClient {

    @Override
    public ToolInvocationResponse invoke(ToolInvocationRequest request, ToolDefinition definition) {
        long start = System.currentTimeMillis();
        if ("weather.lookup".equalsIgnoreCase(definition.name())) {
            String city = String.valueOf(request.arguments().getOrDefault("city", "beijing"));
            return ToolInvocationResponse.success(
                    Map.of(
                            "city", city,
                            "temperature", "22C",
                            "condition", "sunny",
                            "queriedAt", Instant.now().toString()
                    ),
                    System.currentTimeMillis() - start
            );
        }

        if ("db.query".equalsIgnoreCase(definition.name())) {
            return ToolInvocationResponse.success(
                    Map.of(
                            "rows", 1,
                            "data", "mock-result"
                    ),
                    System.currentTimeMillis() - start
            );
        }

        return ToolInvocationResponse.success(
                Map.of(
                        "tool", definition.name(),
                        "echo", request.arguments(),
                        "handled", true
                ),
                System.currentTimeMillis() - start
        );
    }
}
