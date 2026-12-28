package com.smartllmgateway.cache;

/**
 * Represents the outcome of looking up a request across Exact Cache and Semantic Cache.
 */
public record CacheLookupResult(
        boolean hit,
        String cacheType,
        String cachedAnswer,
        String modelUsed,
        Double similarityScore,
        boolean redisAvailable
) {
    public static CacheLookupResult miss(boolean redisAvailable) {
        return new CacheLookupResult(false, "NONE", null, null, null, redisAvailable);
    }

    public static CacheLookupResult exactHit(String answer, String modelUsed, boolean redisAvailable) {
        return new CacheLookupResult(true, "EXACT", answer, modelUsed, 1.0, redisAvailable);
    }

    public static CacheLookupResult semanticHit(String answer, String modelUsed, double similarityScore, boolean redisAvailable) {
        return new CacheLookupResult(true, "SEMANTIC", answer, modelUsed, similarityScore, redisAvailable);
    }
}
