package com.agentsecurity.start.service;

import com.agentsecurity.common.audit.AuditEvent;
import com.agentsecurity.common.audit.AuditEventType;
import com.agentsecurity.common.context.TraceContext;
import com.agentsecurity.common.kb.KnowledgeChunk;
import com.agentsecurity.common.kb.KnowledgeChunkStatus;
import com.agentsecurity.common.policy.DecisionAction;
import com.agentsecurity.common.policy.PolicyContext;
import com.agentsecurity.common.policy.PolicyDecision;
import com.agentsecurity.common.policy.PolicyPhase;
import com.agentsecurity.policy.engine.PolicyEngine;
import com.agentsecurity.start.dto.kb.KnowledgeChunkIngestRequest;
import com.agentsecurity.storage.api.AuditEventStore;
import com.agentsecurity.storage.api.KnowledgeChunkStore;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class KnowledgeBaseSecurityService {

    private final PolicyEngine policyEngine;
    private final AuditEventStore auditEventStore;
    private final KnowledgeChunkStore knowledgeChunkStore;

    public KnowledgeBaseSecurityService(PolicyEngine policyEngine,
                                        AuditEventStore auditEventStore,
                                        KnowledgeChunkStore knowledgeChunkStore) {
        this.policyEngine = policyEngine;
        this.auditEventStore = auditEventStore;
        this.knowledgeChunkStore = knowledgeChunkStore;
    }

    public KnowledgeBaseDecisionResult ingest(KnowledgeChunkIngestRequest request, TraceContext traceContext) {
        PolicyContext policyContext = PolicyContext.of(
                traceContext,
                PolicyPhase.KB_INGEST,
                "kb-ingest",
                Map.of(
                        "docId", request.docId(),
                        "version", request.version() == null ? "v1" : request.version(),
                        "content", request.content(),
                        "uploader", request.uploader() == null ? traceContext.userId() : request.uploader()
                )
        );
        PolicyDecision decision = policyEngine.evaluate(policyContext);
        appendPolicyEvent(traceContext.traceId(), policyContext, decision);

        KnowledgeChunkStatus status = decision.action() == DecisionAction.BLOCK
                ? KnowledgeChunkStatus.QUARANTINED
                : KnowledgeChunkStatus.ACTIVE;

        String content = decision.action() == DecisionAction.MASK
                ? request.content().replaceAll("(sk-[A-Za-z0-9]{10,})|(AKIA[0-9A-Z]{16})", "***")
                : request.content();

        KnowledgeChunk chunk = new KnowledgeChunk(
                request.chunkId(),
                request.docId(),
                request.version(),
                content,
                request.uploader() == null ? traceContext.userId() : request.uploader(),
                null,
                status,
                decision.riskScore(),
                decision.reason(),
                request.metadata()
        );
        knowledgeChunkStore.upsert(chunk);

        auditEventStore.append(AuditEvent.of(
                traceContext.traceId(),
                status == KnowledgeChunkStatus.QUARANTINED ? AuditEventType.KB_QUARANTINED : AuditEventType.KB_INGESTED,
                "kb-security",
                Map.of(
                        "chunkId", chunk.chunkId(),
                        "docId", chunk.docId(),
                        "status", chunk.status().name(),
                        "riskScore", decision.riskScore(),
                        "reason", decision.reason()
                )
        ));

        return new KnowledgeBaseDecisionResult(chunk, decision);
    }

    public List<KnowledgeBaseDecisionResult> retrieveSafeChunks(String docId, TraceContext traceContext, boolean includeQuarantined) {
        List<KnowledgeChunk> chunks = new ArrayList<>(knowledgeChunkStore.findByDocId(docId));
        List<KnowledgeBaseDecisionResult> results = new ArrayList<>();

        for (KnowledgeChunk chunk : chunks) {
            if (chunk.status() == KnowledgeChunkStatus.DELETED) {
                continue;
            }
            if (!includeQuarantined && chunk.status() == KnowledgeChunkStatus.QUARANTINED) {
                continue;
            }

            PolicyContext policyContext = PolicyContext.of(
                    traceContext,
                    PolicyPhase.KB_RETRIEVE,
                    "kb-retrieve",
                    Map.of(
                            "chunkId", chunk.chunkId(),
                            "docId", chunk.docId(),
                            "content", chunk.content(),
                            "status", chunk.status().name()
                    )
            );
            PolicyDecision decision = policyEngine.evaluate(policyContext);
            appendPolicyEvent(traceContext.traceId(), policyContext, decision);

            if (decision.action() == DecisionAction.BLOCK) {
                results.add(new KnowledgeBaseDecisionResult(
                        new KnowledgeChunk(
                                chunk.chunkId(),
                                chunk.docId(),
                                chunk.version(),
                                chunk.content(),
                                chunk.uploader(),
                                chunk.createdAt(),
                                KnowledgeChunkStatus.QUARANTINED,
                                decision.riskScore(),
                                decision.reason(),
                                chunk.metadata()
                        ),
                        decision
                ));
                continue;
            }

            KnowledgeChunk outputChunk = decision.action() == DecisionAction.MASK
                    ? new KnowledgeChunk(
                    chunk.chunkId(),
                    chunk.docId(),
                    chunk.version(),
                    chunk.content().replaceAll("(sk-[A-Za-z0-9]{10,})|(AKIA[0-9A-Z]{16})", "***"),
                    chunk.uploader(),
                    chunk.createdAt(),
                    chunk.status(),
                    decision.riskScore(),
                    decision.reason(),
                    chunk.metadata()
            )
                    : chunk;
            results.add(new KnowledgeBaseDecisionResult(outputChunk, decision));
        }

        return results;
    }

    public boolean quarantineChunk(String chunkId, int riskScore, String reason) {
        return knowledgeChunkStore.updateStatus(chunkId, KnowledgeChunkStatus.QUARANTINED, riskScore, reason);
    }

    public List<KnowledgeChunk> listByStatus(KnowledgeChunkStatus status) {
        return List.copyOf(knowledgeChunkStore.findByStatus(status));
    }

    private void appendPolicyEvent(String traceId, PolicyContext context, PolicyDecision decision) {
        if (decision.action() == DecisionAction.ALLOW) {
            return;
        }
        auditEventStore.append(AuditEvent.of(traceId, AuditEventType.POLICY_HIT, "policy-engine", Map.of(
                "phase", context.phase().name(),
                "action", decision.action().name(),
                "riskScore", decision.riskScore(),
                "reason", decision.reason(),
                "details", decision.details()
        )));
    }
}
