package com.smartllmgateway.limiter;

/**
 * Abstraction for per-API-key token bucket rate limiting.
 */
public interface RateLimiterService {

    /**
     * Attempts to consume 1 token for the given API key.
     */
    RateLimitResult tryConsume(String apiKey);

    /**
     * Whether the primary distributed Redis backend is currently healthy/reachable.
     */
    boolean isRedisAvailable();

    /**
     * Number of rate-limit checks served via the in-memory ConcurrentHashMap fallback.
     */
    long getFallbackUsageCount();

    /**
     * Last recorded Redis connectivity/operation error, or null if healthy.
     */
    String getLastRedisError();
}
