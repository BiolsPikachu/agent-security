package com.agentsecurity.model.client;

import com.agentsecurity.common.model.ModelRequest;
import com.agentsecurity.common.model.ModelResponse;

public interface ModelProviderClient {

    ModelResponse chat(ModelRequest request);
}
