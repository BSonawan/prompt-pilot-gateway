package com.smartllmgateway.dto;

import java.math.BigDecimal;

public record GatewayStatsDto(
        long totalRequests,
        long successfulRequests,
        long failedRequests,
        long rateLimitedRequests,
        long exactCacheHits,
        long semanticCacheHits,
        long cacheMisses,
        double cacheHitRatePercentage,
        boolean redisAvailable,
        long inMemoryFallbackCount,
        String circuitBreakerState,
        long primaryModelUsageCount,
        long backupModelUsageCount,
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
        double overallTokenReductionPercentage,
        double averageResponseTimeMs,
        BigDecimal totalEstimatedCostUsd,
        BigDecimal totalActualCostUsd
) {
}
