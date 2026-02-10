package com.agentsecurity.start.dto.policy;

import java.util.List;

public record PolicyRuleSummaryDto(
        String name,
        int priority,
        String type,
        boolean dynamic,
        List<String> notes
) {
}
