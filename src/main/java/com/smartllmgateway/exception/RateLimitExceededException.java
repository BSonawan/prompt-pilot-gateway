package com.smartllmgateway.exception;

/**
 * Thrown when an API key exceeds its configured token bucket quota.
 * Mapped to HTTP 429 Too Many Requests by GlobalExceptionHandler.
 */
public class RateLimitExceededException extends RuntimeException {

    private final String maskedApiKey;
    private final long retryAfterSeconds;
    private final long capacity;

    public RateLimitExceededException(String maskedApiKey, long retryAfterSeconds, long capacity) {
        super("Rate limit of " + capacity + " requests exceeded for API key " + maskedApiKey
                + ". Retry after " + Math.max(1L, retryAfterSeconds) + " seconds.");
        this.maskedApiKey = maskedApiKey;
        this.retryAfterSeconds = Math.max(1L, retryAfterSeconds);
        this.capacity = capacity;
    }

    public String getMaskedApiKey() {
        return maskedApiKey;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }

    public long getCapacity() {
        return capacity;
    }
}
