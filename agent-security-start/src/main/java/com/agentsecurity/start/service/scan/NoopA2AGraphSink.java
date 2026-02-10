package com.agentsecurity.start.service.scan;

import com.agentsecurity.common.graph.A2AGraphSnapshot;

public class NoopA2AGraphSink implements A2AGraphSink {

    @Override
    public String name() {
        return "noop";
    }

    @Override
    public void persist(A2AGraphSnapshot snapshot) {
        // no-op
    }
}
