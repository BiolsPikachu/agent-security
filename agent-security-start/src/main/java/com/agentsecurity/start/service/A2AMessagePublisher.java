package com.agentsecurity.start.service;

import com.agentsecurity.common.a2a.A2AMessageEnvelope;

import java.util.Map;

public interface A2AMessagePublisher {

    boolean isEnabled();

    void publish(A2AMessageEnvelope envelope, Map<String, Object> relayOutput);
}
