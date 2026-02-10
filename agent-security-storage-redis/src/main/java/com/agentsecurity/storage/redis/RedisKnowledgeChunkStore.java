package com.agentsecurity.storage.redis;

import com.agentsecurity.common.kb.KnowledgeChunk;
import com.agentsecurity.common.kb.KnowledgeChunkStatus;
import com.agentsecurity.storage.api.KnowledgeChunkStore;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;

public class RedisKnowledgeChunkStore implements KnowledgeChunkStore {

    private static final String KEY_PREFIX = "kb:chunk:";
    private static final String DOC_INDEX_PREFIX = "kb:doc:";
    private static final String STATUS_INDEX_PREFIX = "kb:status:";

    private final RedisRespClient redisClient;
    private final ObjectMapper objectMapper;

    public RedisKnowledgeChunkStore(RedisRespClient redisClient, ObjectMapper objectMapper) {
        this.redisClient = redisClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public void upsert(KnowledgeChunk chunk) {
        try {
            Optional<KnowledgeChunk> existing = findByChunkId(chunk.chunkId());
            redisClient.set(KEY_PREFIX + chunk.chunkId(), objectMapper.writeValueAsString(chunk));
            redisClient.sadd(DOC_INDEX_PREFIX + chunk.docId(), chunk.chunkId());
            redisClient.sadd(STATUS_INDEX_PREFIX + chunk.status().name(), chunk.chunkId());

            if (existing.isPresent() && existing.get().status() != chunk.status()) {
                redisClient.srem(STATUS_INDEX_PREFIX + existing.get().status().name(), chunk.chunkId());
            }
        } catch (Exception exception) {
            throw new RuntimeException("failed to write kb chunk to redis", exception);
        }
    }

    @Override
    public Optional<KnowledgeChunk> findByChunkId(String chunkId) {
        try {
            String payload = redisClient.getString(KEY_PREFIX + chunkId);
            if (payload == null || payload.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(payload, KnowledgeChunk.class));
        } catch (Exception exception) {
            throw new RuntimeException("failed to read kb chunk from redis", exception);
        }
    }

    @Override
    public Collection<KnowledgeChunk> findByDocId(String docId) {
        Set<String> chunkIds = redisClient.smembers(DOC_INDEX_PREFIX + docId);
        Collection<KnowledgeChunk> chunks = new ArrayList<>();
        for (String chunkId : chunkIds) {
            findByChunkId(chunkId).ifPresent(chunks::add);
        }
        return chunks;
    }

    @Override
    public Collection<KnowledgeChunk> findByStatus(KnowledgeChunkStatus status) {
        Set<String> chunkIds = redisClient.smembers(STATUS_INDEX_PREFIX + status.name());
        Collection<KnowledgeChunk> chunks = new ArrayList<>();
        for (String chunkId : chunkIds) {
            findByChunkId(chunkId).ifPresent(chunks::add);
        }
        return chunks;
    }

    @Override
    public boolean updateStatus(String chunkId, KnowledgeChunkStatus status, int riskScore, String riskReason) {
        Optional<KnowledgeChunk> existing = findByChunkId(chunkId);
        if (existing.isEmpty()) {
            return false;
        }

        KnowledgeChunk current = existing.get();
        KnowledgeChunk updated = new KnowledgeChunk(
                current.chunkId(),
                current.docId(),
                current.version(),
                current.content(),
                current.uploader(),
                current.createdAt(),
                status,
                riskScore,
                riskReason,
                current.metadata()
        );
        upsert(updated);
        return true;
    }
}
