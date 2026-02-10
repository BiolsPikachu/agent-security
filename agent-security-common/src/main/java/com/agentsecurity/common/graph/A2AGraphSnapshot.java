package com.agentsecurity.common.graph;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record A2AGraphSnapshot(
        String graphId,
        Instant createdAt,
        List<A2AGraphNode> nodes,
        List<A2AGraphEdge> edges
) {

    public A2AGraphSnapshot {
        graphId = graphId == null ? "a2a-graph" : graphId;
        createdAt = createdAt == null ? Instant.now() : createdAt;
        nodes = nodes == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(nodes));
        edges = edges == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(edges));
    }
}
