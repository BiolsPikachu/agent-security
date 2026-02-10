package com.agentsecurity.start.dto;

import java.util.Map;

public record ToolInvokeResponseDto(
        String traceId,
        String action,
        boolean success,
        Map<String, Object> payload,
        String errorCode,
        String errorMessage,
        String policyReason
) {
}
