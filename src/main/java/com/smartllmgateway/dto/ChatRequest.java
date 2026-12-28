package com.smartllmgateway.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.util.List;

@Schema(description = "Chat completion request routed through the Smart LLM Gateway pipeline")
public record ChatRequest(
        @Schema(description = "API key identifying the caller (can also be sent in X-API-Key header)", example = "student-demo-key-1")
        String apiKey,

        @Schema(description = "Target LLM model name", example = "gpt-4o-mini")
        String model,

        @Schema(description = "System instructions defining assistant behavior", example = "You are a concise Java backend tutor.")
        String systemPrompt,

        @NotBlank(message = "Prompt must not be blank")
        @Schema(description = "User's current question or instruction", example = "Explain token bucket rate limiting in simple terms.")
        String prompt,

        @Valid
        @Schema(description = "Prior conversation turns")
        List<ChatMessage> history,

        @Schema(description = "Reference documents or knowledge snippets")
        List<String> documents,

        @Schema(description = "Additional request context string")
        String context,

        @Schema(description = "Enable or disable smart caching for this request (default: true)", example = "true")
        Boolean cacheEnabled,

        @DecimalMin(value = "0.0", message = "semanticThreshold must be >= 0.0")
        @DecimalMax(value = "1.0", message = "semanticThreshold must be <= 1.0")
        @Schema(description = "Optional semantic cache similarity threshold override (0.0 to 1.0)", example = "0.90")
        Double semanticThreshold,

        @Min(value = 16, message = "maxOutputTokens must be at least 16")
        @Max(value = 8192, message = "maxOutputTokens must not exceed 8192")
        @Schema(description = "Maximum output tokens limit", example = "512")
        Integer maxOutputTokens,

        @DecimalMin(value = "0.0", message = "temperature must be >= 0.0")
        @DecimalMax(value = "2.0", message = "temperature must be <= 2.0")
        @Schema(description = "Sampling temperature", example = "0.2")
        Double temperature,

        @Valid
        @Schema(description = "Independent per-technique optimizer controls")
        OptimizerOverridesDto optimizerConfig
) {
}
