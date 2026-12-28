package com.smartllmgateway.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Gateway response including answer, cache status, circuit breaker state, and token verification metrics")
public record ChatResponse(
        String requestId,
        String answer,
        String modelRequested,
        String modelUsed,
        String providerUsed,
        boolean backupProviderUsed,
        String circuitBreakerState,
        boolean cacheHit,
        String cacheType,
        Double semanticSimilarityScore,
        boolean redisAvailable,
        boolean rateLimitFallbackUsed,
        long rateLimitRemainingTokens,
        long responseTimeMs,
        TokenUsageDto tokenUsage,
        OptimizationDetailsDto optimizationDetails
) {
}
