package com.agentsecurity.start.service;

import com.agentsecurity.common.a2a.A2AMessageEnvelope;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

public class A2ASignatureService {

    private final String secret;
    private final boolean signatureEnabled;
    private final ObjectMapper objectMapper;

    public A2ASignatureService(String secret, boolean signatureEnabled, ObjectMapper objectMapper) {
        this.secret = secret == null || secret.isBlank() ? "change-me-a2a-secret" : secret;
        this.signatureEnabled = signatureEnabled;
        this.objectMapper = objectMapper;
    }

    public String sign(A2AMessageEnvelope envelope) {
        try {
            String canonical = canonicalize(envelope);
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] signature = mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(signature);
        } catch (Exception exception) {
            throw new RuntimeException("failed to sign A2A message", exception);
        }
    }

    public boolean verify(A2AMessageEnvelope envelope) {
        if (!signatureEnabled) {
            return true;
        }
        if (envelope.signature() == null || envelope.signature().isBlank()) {
            return false;
        }
        String expected = sign(new A2AMessageEnvelope(
                envelope.messageId(),
                envelope.traceId(),
                envelope.runId(),
                envelope.fromAgentId(),
                envelope.toAgentId(),
                envelope.intent(),
                envelope.payload(),
                envelope.attachments(),
                envelope.securityContext(),
                envelope.nonce(),
                envelope.sentAt(),
                envelope.ttlMillis(),
                ""
        ));
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), envelope.signature().getBytes(StandardCharsets.UTF_8));
    }

    private String canonicalize(A2AMessageEnvelope envelope) {
        try {
            String payloadJson = objectMapper.writeValueAsString(envelope.payload());
            String attachmentsJson = objectMapper.writeValueAsString(envelope.attachments());
            String contextJson = objectMapper.writeValueAsString(envelope.securityContext());
            return String.join("|",
                    safe(envelope.messageId()),
                    safe(envelope.traceId()),
                    safe(envelope.runId()),
                    safe(envelope.fromAgentId()),
                    safe(envelope.toAgentId()),
                    safe(envelope.intent()),
                    payloadJson,
                    attachmentsJson,
                    contextJson,
                    safe(envelope.nonce()),
                    String.valueOf(envelope.sentAt().toEpochMilli()),
                    String.valueOf(envelope.ttlMillis())
            );
        } catch (JsonProcessingException exception) {
            throw new RuntimeException("failed to canonicalize A2A message", exception);
        }
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }
}
