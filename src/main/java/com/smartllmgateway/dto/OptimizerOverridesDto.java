package com.smartllmgateway.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@Schema(description = "Per-request independent overrides for token optimization techniques")
public record OptimizerOverridesDto(
        @Schema(description = "Master switch to enable/disable optimization for this request")
        Boolean optimizationEnabled,

        @Schema(description = "Enable or disable chat history compression/summarization")
        Boolean chatHistoryOptimizationEnabled,

        @Schema(description = "Enable or disable relevant document section filtering")
        Boolean documentOptimizationEnabled,

        @Schema(description = "Enable or disable duplicate paragraph/text removal")
        Boolean duplicateRemovalEnabled,

        @Schema(description = "Enable or disable response length/max-output-token control")
        Boolean responseLengthControlEnabled,

        @Schema(description = "Number of most recent non-system messages to keep verbatim", example = "4")
        Integer keepRecentMessages,

        @Schema(description = "Maximum number of relevant document sections to keep", example = "3")
        Integer maxDocumentSections,

        @Schema(description = "Maximum output tokens requested from the model", example = "300")
        Integer maxOutputTokens,

        @Min(value = 16, message = "maxInputTokens must be at least 16")
        @Max(value = 1000000, message = "maxInputTokens must not exceed 1000000")
        @Schema(description = "Maximum input tokens allowed before token-budget trimming / rejection", example = "2048")
        Integer maxInputTokens,

        @Schema(description = "Whether to append a concise reply instruction when controlling output length")
        Boolean appendConcisePromptInstruction
) {
}
