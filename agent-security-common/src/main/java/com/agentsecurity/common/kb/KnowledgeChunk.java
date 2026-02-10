package com.agentsecurity.common.kb;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public record KnowledgeChunk(
        String chunkId,
        String docId,
        String version,
        String content,
        String uploader,
        Instant createdAt,
        KnowledgeChunkStatus status,
        int riskScore,
        String riskReason,
        Map<String, String> metadata
) {

    public KnowledgeChunk {
        chunkId = chunkId == null || chunkId.isBlank() ? UUID.randomUUID().toString() : chunkId;
        Objects.requireNonNull(docId, "docId cannot be null");
        version = version == null ? "v1" : version;
        content = content == null ? "" : content;
        uploader = uploader == null ? "unknown" : uploader;
        createdAt = createdAt == null ? Instant.now() : createdAt;
        status = status == null ? KnowledgeChunkStatus.ACTIVE : status;
        riskScore = Math.max(0, Math.min(100, riskScore));
        riskReason = riskReason == null ? "" : riskReason;
        metadata = metadata == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(metadata));
    }
}
