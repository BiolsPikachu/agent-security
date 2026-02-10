package com.agentsecurity.common.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public record ModelResponse(
        String content,
        List<ToolCall> toolCalls,
        String finishReason,
        Map<String, Object> metadata
) {

    public ModelResponse {
        content = content == null ? "" : content;
        toolCalls = toolCalls == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(toolCalls));
        finishReason = finishReason == null ? "stop" : finishReason;
        metadata = metadata == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(metadata));
    }
}
