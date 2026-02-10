package com.agentsecurity.start.dto.a2a;

import java.util.Map;

public record A2AAttachmentDto(
        String sourceType,
        String sourceId,
        String version,
        String checksum,
        Map<String, String> metadata
) {
}
