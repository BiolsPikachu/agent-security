package com.agentsecurity.common.tool;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public record ToolInvocationResponse(
        boolean success,
        Map<String, Object> payload,
        String errorCode,
        String errorMessage,
        long durationMillis
) {

    public ToolInvocationResponse {
        payload = payload == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(payload));
        errorCode = errorCode == null ? "" : errorCode;
        errorMessage = errorMessage == null ? "" : errorMessage;
    }

    public static ToolInvocationResponse success(Map<String, Object> payload, long durationMillis) {
        return new ToolInvocationResponse(true, payload, "", "", durationMillis);
    }

    public static ToolInvocationResponse failure(String errorCode, String errorMessage, long durationMillis) {
        return new ToolInvocationResponse(false, Collections.emptyMap(), errorCode, errorMessage, durationMillis);
    }
}
