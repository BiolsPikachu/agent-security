package com.agentsecurity.tool.client;

import com.agentsecurity.common.tool.ToolDefinition;
import com.agentsecurity.common.tool.ToolInvocationRequest;
import com.agentsecurity.common.tool.ToolInvocationResponse;

public interface ToolProviderClient {

    ToolInvocationResponse invoke(ToolInvocationRequest request, ToolDefinition definition);
}
