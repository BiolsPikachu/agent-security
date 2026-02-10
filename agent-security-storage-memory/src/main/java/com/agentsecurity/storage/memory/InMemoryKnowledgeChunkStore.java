package com.agentsecurity.storage.memory;

import com.agentsecurity.common.kb.KnowledgeChunk;
import com.agentsecurity.common.kb.KnowledgeChunkStatus;
import com.agentsecurity.storage.api.KnowledgeChunkStore;

import java.util.Collection;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryKnowledgeChunkStore implements KnowledgeChunkStore {

    private final ConcurrentHashMap<String, KnowledgeChunk> chunks = new ConcurrentHashMap<>();

    @Override
    public void upsert(KnowledgeChunk chunk) {
        chunks.put(chunk.chunkId(), chunk);
    }

    @Override
    public Optional<KnowledgeChunk> findByChunkId(String chunkId) {
        return Optional.ofNullable(chunks.get(chunkId));
    }

    @Override
    public Collection<KnowledgeChunk> findByDocId(String docId) {
        return chunks.values().stream().filter(chunk -> chunk.docId().equals(docId)).toList();
    }

    @Override
    public Collection<KnowledgeChunk> findByStatus(KnowledgeChunkStatus status) {
        return chunks.values().stream().filter(chunk -> chunk.status() == status).toList();
    }

    @Override
    public boolean updateStatus(String chunkId, KnowledgeChunkStatus status, int riskScore, String riskReason) {
        return chunks.computeIfPresent(chunkId, (ignored, existing) -> new KnowledgeChunk(
                existing.chunkId(),
                existing.docId(),
                existing.version(),
                existing.content(),
                existing.uploader(),
                existing.createdAt(),
                status,
                riskScore,
                riskReason,
                existing.metadata()
        )) != null;
    }
}
