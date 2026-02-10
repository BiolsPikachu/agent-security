package com.agentsecurity.start.service;

import com.agentsecurity.common.kb.KnowledgeChunk;
import com.agentsecurity.common.policy.PolicyDecision;

public record KnowledgeBaseDecisionResult(KnowledgeChunk chunk, PolicyDecision decision) {
}
