package com.agentsecurity.start.service;

import com.agentsecurity.common.a2a.A2AMessageEnvelope;

import java.time.Instant;
import java.util.Map;

public record A2AKafkaMessage(
        A2AMessageEnvelope envelope,
        Map<String, Object> relayOutput,
        Instant publishedAt
) {

    public A2AKafkaMessage {
        publishedAt = publishedAt == null ? Instant.now() : publishedAt;
    }
}
