package com.agentsecurity.start.dto;

import jakarta.validation.constraints.NotBlank;

public record MessageDto(
        @NotBlank(message = "role is required") String role,
        @NotBlank(message = "content is required") String content
) {
}
