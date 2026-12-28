package com.smartllmgateway.limiter;

/**
 * Result of checking an API key against the token bucket rate limiter.
 */
public record RateLimitResult(
        boolean allowed,
        long remainingTokens,
        long retryAfterSeconds,
        boolean fallbackUsed,
        boolean redisAvailable,
        long capacity
) {
}
