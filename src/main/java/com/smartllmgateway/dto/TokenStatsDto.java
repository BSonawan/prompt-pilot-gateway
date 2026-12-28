package com.smartllmgateway.dto;

import java.math.BigDecimal;

public record TokenStatsDto(
        long totalInputTokensBeforeOptimization,
        long totalInputTokensAfterOptimization,
        long totalActualProviderInputTokens,
        long totalOutputTokens,
        long totalTokensSaved,
        long optimizerTokensSaved,
        long cacheInputTokensSaved,
        long cacheOutputTokensSaved,
        long totalCacheTokensSaved,
        long combinedTokensSaved,
        double tokenReductionPercentage,
        long historyTokensSaved,
        long documentTokensSaved,
        long duplicateTokensSaved,
        BigDecimal totalEstimatedCostUsd,
        BigDecimal totalActualCostUsd
) {
}
