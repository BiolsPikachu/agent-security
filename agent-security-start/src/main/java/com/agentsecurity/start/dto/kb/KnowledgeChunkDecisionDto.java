package com.agentsecurity.start.dto.kb;

import com.agentsecurity.common.kb.KnowledgeChunkStatus;

import java.util.Map;

public record KnowledgeChunkDecisionDto(
        String chunkId,
        String docId,
        String version,
        KnowledgeChunkStatus status,
        int riskScore,
        String reason,
        Map<String, String> metadata,
        String content
) {
}
