package com.agentsecurity.common.graph;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public record A2AGraphEdge(
        String fromAgentId,
        String toAgentId,
        String intent,
        long count,
        int maxRiskScore,
        Map<String, Object> attributes
) {

    public A2AGraphEdge {
        fromAgentId = fromAgentId == null ? "unknown-agent" : fromAgentId;
        toAgentId = toAgentId == null ? "unknown-agent" : toAgentId;
        intent = intent == null ? "relay_text" : intent;
        count = Math.max(0, count);
        maxRiskScore = Math.max(0, Math.min(100, maxRiskScore));
        attributes = attributes == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(attributes));
    }
}
