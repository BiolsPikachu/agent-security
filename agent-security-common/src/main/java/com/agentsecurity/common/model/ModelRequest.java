package com.agentsecurity.common.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record ModelRequest(
        String model,
        List<ChatMessage> messages,
        double temperature,
        int maxTokens,
        Map<String, Object> metadata
) {

    public ModelRequest {
        model = Objects.requireNonNullElse(model, "gpt-4o-mini");
        messages = messages == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(messages));
        temperature = Math.max(0.0d, Math.min(2.0d, temperature));
        maxTokens = maxTokens <= 0 ? 1024 : maxTokens;
        metadata = metadata == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(metadata));
    }

    public String flattenedPrompt() {
        return messages.stream().map(ChatMessage::content).reduce("", (left, right) -> left + "\n" + right).trim();
    }
}
