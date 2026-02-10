package com.agentsecurity.start.service;

import com.agentsecurity.start.dto.openai.OpenAiChatCompletionResponseDto;

public record OpenAiGatewayResponse(String traceId,
                                    OpenAiChatCompletionResponseDto response,
                                    String policyAction,
                                    String policyReason) {
}
