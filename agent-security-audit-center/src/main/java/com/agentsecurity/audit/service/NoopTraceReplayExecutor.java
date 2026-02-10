package com.agentsecurity.audit.service;

import com.agentsecurity.common.audit.TraceSnapshot;

import java.util.Map;

public class NoopTraceReplayExecutor implements TraceReplayExecutor {

    @Override
    public Map<String, Object> replay(TraceSnapshot snapshot) {
        return Map.of(
                "eventCount", snapshot.events().size(),
                "mode", "noop",
                "message", "no downstream replay executor configured"
        );
    }
}
