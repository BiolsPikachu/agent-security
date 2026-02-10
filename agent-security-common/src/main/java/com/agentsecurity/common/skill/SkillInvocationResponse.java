package com.agentsecurity.common.skill;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public record SkillInvocationResponse(
        boolean success,
        Map<String, Object> output,
        String errorCode,
        String errorMessage,
        long durationMillis
) {

    public SkillInvocationResponse {
        output = output == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(output));
        errorCode = errorCode == null ? "" : errorCode;
        errorMessage = errorMessage == null ? "" : errorMessage;
    }

    public static SkillInvocationResponse success(Map<String, Object> output, long durationMillis) {
        return new SkillInvocationResponse(true, output, "", "", durationMillis);
    }

    public static SkillInvocationResponse failure(String errorCode, String errorMessage, long durationMillis) {
        return new SkillInvocationResponse(false, Map.of(), errorCode, errorMessage, durationMillis);
    }
}
