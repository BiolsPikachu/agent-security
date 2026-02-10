package com.agentsecurity.storage.api;

import com.agentsecurity.common.kb.KnowledgeChunk;
import com.agentsecurity.common.kb.KnowledgeChunkStatus;

import java.util.Collection;
import java.util.Optional;

public interface KnowledgeChunkStore {

    void upsert(KnowledgeChunk chunk);

    Optional<KnowledgeChunk> findByChunkId(String chunkId);

    Collection<KnowledgeChunk> findByDocId(String docId);

    Collection<KnowledgeChunk> findByStatus(KnowledgeChunkStatus status);

    boolean updateStatus(String chunkId, KnowledgeChunkStatus status, int riskScore, String riskReason);
}
