package com.agentsecurity.start.service.scan;

import com.agentsecurity.common.graph.A2AGraphSnapshot;

public interface A2AGraphSink {

    String name();

    void persist(A2AGraphSnapshot snapshot);
}
