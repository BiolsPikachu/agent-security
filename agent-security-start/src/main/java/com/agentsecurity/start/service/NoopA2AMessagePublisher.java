package com.agentsecurity.start.service;

import com.agentsecurity.common.a2a.A2AMessageEnvelope;

import java.util.Map;

public class NoopA2AMessagePublisher implements A2AMessagePublisher {

    @Override
    public boolean isEnabled() {
        return false;
    }

    @Override
    public void publish(A2AMessageEnvelope envelope, Map<String, Object> relayOutput) {
        // no-op
    }
}
