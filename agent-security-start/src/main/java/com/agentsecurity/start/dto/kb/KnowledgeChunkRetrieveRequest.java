package com.agentsecurity.start.dto.kb;

import jakarta.validation.constraints.NotBlank;

public record KnowledgeChunkRetrieveRequest(
        String traceId,
        String tenantId,
        String agentId,
        String sessionId,
        String userId,
        @NotBlank(message = "docId is required") String docId,
        boolean includeQuarantined
) {
}
