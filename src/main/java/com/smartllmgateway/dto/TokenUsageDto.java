package com.smartllmgateway.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "Measured token counts, savings, and cost breakdown")
public record TokenUsageDto(
        @Schema(description = "Tokenizer encoding used for pre-call and post-optimization token counting")
        String tokenizerName,

        @Schema(description = "Estimated input tokens before optimization")
        int originalEstimatedInputTokens,

        @Schema(description = "Estimated input tokens after optimization")
        int optimizedEstimatedInputTokens,

        @Schema(description = "Actual prompt/input tokens reported by the LLM provider (null when cache hit or unavailable)")
        Integer actualProviderInputTokens,

        @Schema(description = "Output completion tokens (from provider when available, otherwise tokenizer-estimated)")
        int outputTokens,

        @Schema(description = "True when outputTokens came directly from the LLM provider API response")
        boolean outputTokensFromProvider,

        @Schema(description = "Total tokens (actual provider total when available, otherwise optimized input + output)")
        int totalTokens,

        @Schema(description = "Input tokens saved by the optimizer (original - optimized; negative if optimization increased tokens)")
        int tokensSavedByOptimization,

        @Schema(description = "Total tokens avoided by serving from cache (input + cached output tokens; 0 on cache miss)")
        int tokensSavedByCache,

        @Schema(description = "Percentage token reduction using ((Original - Optimized) / Original) * 100")
        double tokenReductionPercentage,

        @Schema(description = "Tokens saved specifically by Chat History Optimization")
        int historyTokensSaved,

        @Schema(description = "Tokens saved specifically by Document Optimization")
        int documentTokensSaved,

        @Schema(description = "Tokens saved specifically by Duplicate Text Removal")
        int duplicateTokensSaved,

        @Schema(description = "Input token change from Response Length Control (positive = saved, negative = added)")
        int responseLengthTokensDelta,

        @Schema(description = "Input tokens trimmed to enforce maxInputTokens budget")
        int budgetTokensSaved,

        @Schema(description = "True if optimization caused an input token increase instead of reduction")
        boolean tokenIncreaseDetected,

        @Schema(description = "Estimated API cost in USD based on configured model pricing (null if unconfigured)")
        BigDecimal estimatedCostUsd,

        @Schema(description = "Actual API cost in USD based on provider-reported tokens (null if unavailable or unconfigured)")
        BigDecimal actualCostUsd,

        @Schema(description = "True if pricing is configured for the selected model")
        boolean pricingConfigured
) {
}
