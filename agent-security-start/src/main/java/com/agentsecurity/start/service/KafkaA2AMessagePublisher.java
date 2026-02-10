package com.agentsecurity.start.service;

import com.agentsecurity.common.a2a.A2AMessageEnvelope;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.Instant;
import java.util.Map;

public class KafkaA2AMessagePublisher implements A2AMessagePublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String outboundTopic;

    public KafkaA2AMessagePublisher(KafkaTemplate<String, String> kafkaTemplate,
                                    ObjectMapper objectMapper,
                                    String outboundTopic) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.outboundTopic = outboundTopic;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public void publish(A2AMessageEnvelope envelope, Map<String, Object> relayOutput) {
        try {
            A2AKafkaMessage message = new A2AKafkaMessage(envelope, relayOutput, Instant.now());
            String payload = objectMapper.writeValueAsString(message);
            kafkaTemplate.send(outboundTopic, envelope.messageId(), payload);
        } catch (Exception exception) {
            throw new RuntimeException("failed to publish a2a kafka message", exception);
        }
    }
}
