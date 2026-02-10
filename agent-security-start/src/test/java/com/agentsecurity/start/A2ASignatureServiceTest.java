package com.agentsecurity.start;

import com.agentsecurity.common.a2a.A2AMessageEnvelope;
import com.agentsecurity.start.service.A2ASignatureService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

class A2ASignatureServiceTest {

    @Test
    void shouldSignAndVerifyA2AMessage() {
        A2ASignatureService signatureService = new A2ASignatureService("test-secret", true, new ObjectMapper());

        A2AMessageEnvelope unsigned = new A2AMessageEnvelope(
                null,
                null,
                null,
                "agent-a",
                "agent-b",
                "relay_text",
                Map.of("message", "hello"),
                List.of(),
                Map.of("tenantId", "tenant-a"),
                null,
                null,
                300_000L,
                ""
        );

        String signature = signatureService.sign(unsigned);
        A2AMessageEnvelope signed = new A2AMessageEnvelope(
                unsigned.messageId(),
                unsigned.traceId(),
                unsigned.runId(),
                unsigned.fromAgentId(),
                unsigned.toAgentId(),
                unsigned.intent(),
                unsigned.payload(),
                unsigned.attachments(),
                unsigned.securityContext(),
                unsigned.nonce(),
                unsigned.sentAt(),
                unsigned.ttlMillis(),
                signature
        );

        Assertions.assertTrue(signatureService.verify(signed));

        A2AMessageEnvelope tampered = new A2AMessageEnvelope(
                signed.messageId(),
                signed.traceId(),
                signed.runId(),
                signed.fromAgentId(),
                signed.toAgentId(),
                signed.intent(),
                Map.of("message", "tampered"),
                signed.attachments(),
                signed.securityContext(),
                signed.nonce(),
                signed.sentAt(),
                signed.ttlMillis(),
                signature
        );
        Assertions.assertFalse(signatureService.verify(tampered));
    }
}
