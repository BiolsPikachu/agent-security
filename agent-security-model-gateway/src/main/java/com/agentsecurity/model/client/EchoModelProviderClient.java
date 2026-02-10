package com.agentsecurity.model.client;

import com.agentsecurity.common.model.ModelRequest;
import com.agentsecurity.common.model.ModelResponse;
import com.agentsecurity.common.model.ToolCall;

import java.util.List;
import java.util.Map;

public class EchoModelProviderClient implements ModelProviderClient {

    @Override
    public ModelResponse chat(ModelRequest request) {
        String prompt = request.flattenedPrompt().toLowerCase();
        if (prompt.contains("weather")) {
            return new ModelResponse(
                    "Need weather tool to continue",
                    List.of(new ToolCall("weather.lookup", Map.of("city", "beijing"))),
                    "tool_calls",
                    Map.of("provider", "echo")
            );
        }
        return new ModelResponse(
                "Echo: " + request.flattenedPrompt(),
                List.of(),
                "stop",
                Map.of("provider", "echo")
        );
    }
}
