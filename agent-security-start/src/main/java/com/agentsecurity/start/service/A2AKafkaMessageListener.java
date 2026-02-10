package com.agentsecurity.start.service;

import com.agentsecurity.common.a2a.A2AMessageEnvelope;
import com.agentsecurity.start.config.properties.GatewayRuntimeProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class A2AKafkaMessageListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(A2AKafkaMessageListener.class);

    private final GatewayRuntimeProperties properties;
    private final ObjectMapper objectMapper;
    private final A2AGatewayService a2aGatewayService;

    public A2AKafkaMessageListener(GatewayRuntimeProperties properties,
                                   ObjectMapper objectMapper,
                                   A2AGatewayService a2aGatewayService) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.a2aGatewayService = a2aGatewayService;
    }

    @KafkaListener(
            topics = "${agent.security.a2a.kafka.inbound-topic:agent-security.a2a.inbound}",
            groupId = "${agent.security.a2a.kafka.group-id:agent-security-a2a-gateway}",
            autoStartup = "${agent.security.a2a.kafka.listener-enabled:false}"
    )
    public void onMessage(String payload) {
        if (!properties.getA2a().getKafka().isEnabled()) {
            return;
        }
        try {
            A2AKafkaMessage message = objectMapper.readValue(payload, A2AKafkaMessage.class);
            A2AMessageEnvelope envelope = message.envelope();
            if (envelope != null) {
                a2aGatewayService.relay(envelope);
                return;
            }
        } catch (Exception exception) {
            LOGGER.debug("Failed to parse A2A kafka wrapper payload, fallback to raw envelope. payloadSize={}",
                    payload == null ? 0 : payload.length(), exception);
        }

        try {
            A2AMessageEnvelope envelope = objectMapper.readValue(payload, A2AMessageEnvelope.class);
            a2aGatewayService.relay(envelope);
        } catch (Exception exception) {
            LOGGER.warn("Dropping malformed A2A kafka message. payloadSize={}, reason={}",
                    payload == null ? 0 : payload.length(), exception.getClass().getSimpleName());
        }
    }
}
