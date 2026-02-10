package com.agentsecurity.start.dto.scan;

public record ScanRunRequestDto(
        String tenantId,
        String trigger
) {
}
