package com.agentsecurity.start.dto.platform;

import java.util.List;

public record UniversalA2ARouteDto(
        String fromAgentId,
        String toAgentId,
        List<String> intents,
        boolean confirmRequired,
        String note
) {
}
