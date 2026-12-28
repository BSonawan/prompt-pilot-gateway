package com.smartllmgateway.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@Schema(description = "Runtime configuration for all independent token optimizer techniques")
public record OptimizerConfigDto(
        boolean optimizationEnabled,
        boolean chatHistoryOptimizationEnabled,
        boolean documentOptimizationEnabled,
        boolean duplicateRemovalEnabled,
        boolean responseLengthControlEnabled,
        @Min(0) @Max(50) int keepRecentMessages,
        @Min(1) @Max(20) int maxDocumentSections,
        @DecimalMin("0.0") @DecimalMax("1.0") double minDocumentSectionScore,
        @Min(16) @Max(8192) int defaultMaxOutputTokens,
        @Min(16) @Max(1000000) Integer maxInputTokens,
        boolean appendConcisePromptInstruction
) {
}
