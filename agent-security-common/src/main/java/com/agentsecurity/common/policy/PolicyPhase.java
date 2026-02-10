package com.agentsecurity.common.policy;

public enum PolicyPhase {
    INPUT,
    PRE_A2A,
    POST_A2A,
    MODEL_REQUEST,
    MODEL_RESPONSE,
    PRE_SKILL,
    POST_SKILL,
    TOOL_REQUEST,
    TOOL_RESPONSE,
    KB_INGEST,
    KB_RETRIEVE,
    MCP_SCHEMA_SCAN,
    MCP_RUNTIME_SCAN,
    OUTPUT
}
