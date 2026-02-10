package com.agentsecurity.common.model;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public record ToolCall(String name, Map<String, Object> arguments) {

    public ToolCall {
        Objects.requireNonNull(name, "tool name cannot be null");
        arguments = arguments == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(arguments));
    }
}
