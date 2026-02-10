package com.agentsecurity.common.a2a;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public record A2AAttachmentRef(
        String sourceType,
        String sourceId,
        String version,
        String checksum,
        Map<String, String> metadata
) {

    public A2AAttachmentRef {
        sourceType = sourceType == null ? "unknown" : sourceType;
        sourceId = sourceId == null ? "" : sourceId;
        version = version == null ? "" : version;
        checksum = checksum == null ? "" : checksum;
        metadata = metadata == null ? Collections.emptyMap() : Collections.unmodifiableMap(new HashMap<>(metadata));
    }
}
