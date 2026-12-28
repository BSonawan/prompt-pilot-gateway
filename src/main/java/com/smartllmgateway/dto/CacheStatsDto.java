package com.smartllmgateway.dto;

public record CacheStatsDto(
        long exactCacheHits,
        long semanticCacheHits,
        long cacheMisses,
        long totalCacheLookups,
        double exactHitRatePercentage,
        double semanticHitRatePercentage,
        double overallHitRatePercentage,
        long semanticCacheStoredEntries,
        double configuredSimilarityThreshold,
        boolean exactCacheEnabled,
        boolean semanticCacheEnabled
) {
}
