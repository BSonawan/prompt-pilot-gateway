package com.smartllmgateway.dto;

public record RedisStatsDto(
        boolean redisAvailable,
        long inMemoryFallbackCount,
        String rateLimiterMode,
        String exactCacheMode,
        String countersMode,
        String lastRedisError
) {
}
