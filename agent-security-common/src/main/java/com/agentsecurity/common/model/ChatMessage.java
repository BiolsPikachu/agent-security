package com.agentsecurity.common.model;

import java.util.Objects;

public record ChatMessage(String role, String content) {

    public ChatMessage {
        role = Objects.requireNonNullElse(role, "user").toLowerCase();
        content = content == null ? "" : content;
    }
}
