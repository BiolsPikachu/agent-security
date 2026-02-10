package com.agentsecurity.audit.service;

import com.agentsecurity.common.audit.TraceSnapshot;

import java.util.Map;

public interface TraceReplayExecutor {

    Map<String, Object> replay(TraceSnapshot snapshot);
}
