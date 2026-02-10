package com.agentsecurity.start.dto.kb;

public record KnowledgeChunkQuarantineRequest(
        Integer riskScore,
        String reason
) {
}
