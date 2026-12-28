package com.smartllmgateway.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "A single message in the conversation history")
public record ChatMessage(
        @NotBlank(message = "Message role must not be blank")
        @Schema(description = "Message role: system, user, or assistant", example = "user")
        String role,

        @NotBlank(message = "Message content must not be blank")
        @Schema(description = "Text content of the message", example = "What is Spring Boot?")
        String content
) {
}
