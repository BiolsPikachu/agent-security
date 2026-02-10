package com.agentsecurity.common.graph;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public record A2AGraphNode(
        String agentId,
        int inDegree,
        int outDegree,
        Map<String, Object> attributes
) {

    public A2AGraphNode {
        agentId = agentId == null ? "unknown-agent" : agentId;
        inDegree = Math.max(0, inDegree);
        outDegree = Math.max(0, outDegree);
        attributes = attributes == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(attributes));
    }
}
