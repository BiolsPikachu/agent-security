package com.agentsecurity.common.a2a;

import com.agentsecurity.common.context.TraceIdGenerator;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public record A2AMessageEnvelope(
        String messageId,
        String traceId,
        String runId,
        String fromAgentId,
        String toAgentId,
        String intent,
        Map<String, Object> payload,
        List<A2AAttachmentRef> attachments,
        Map<String, String> securityContext,
        String nonce,
        Instant sentAt,
        long ttlMillis,
        String signature
) {

    public A2AMessageEnvelope {
        messageId = messageId == null || messageId.isBlank() ? UUID.randomUUID().toString() : messageId;
        traceId = traceId == null || traceId.isBlank() ? TraceIdGenerator.nextTraceId() : traceId;
        runId = runId == null || runId.isBlank() ? UUID.randomUUID().toString() : runId;
        Objects.requireNonNull(fromAgentId, "fromAgentId cannot be null");
        Objects.requireNonNull(toAgentId, "toAgentId cannot be null");
        intent = intent == null ? "relay_text" : intent;
        payload = payload == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(payload));
        attachments = attachments == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(attachments));
        securityContext = securityContext == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(securityContext));
        nonce = nonce == null || nonce.isBlank() ? UUID.randomUUID().toString() : nonce;
        sentAt = sentAt == null ? Instant.now() : sentAt;
        ttlMillis = ttlMillis <= 0 ? 300_000L : ttlMillis;
        signature = signature == null ? "" : signature;
    }
}
