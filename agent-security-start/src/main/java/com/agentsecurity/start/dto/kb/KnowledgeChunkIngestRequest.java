package com.agentsecurity.start.dto.kb;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record KnowledgeChunkIngestRequest(
        String traceId,
        String tenantId,
        String agentId,
        String sessionId,
        String userId,
        String chunkId,
        @NotBlank(message = "docId is required") String docId,
        String version,
        @NotBlank(message = "content is required") String content,
        String uploader,
        Map<String, String> metadata
) {
}
