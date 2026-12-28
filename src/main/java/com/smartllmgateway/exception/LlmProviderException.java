package com.smartllmgateway.exception;

/**
 * Base exception for failures originating from an upstream LLM provider.
 */
public class LlmProviderException extends RuntimeException {

    private final String providerName;
    private final int statusCode;
    private final boolean retryable;

    public LlmProviderException(String providerName, int statusCode, boolean retryable, String message) {
        super(message);
        this.providerName = providerName;
        this.statusCode = statusCode;
        this.retryable = retryable;
    }

    public LlmProviderException(String providerName, int statusCode, boolean retryable, String message, Throwable cause) {
        super(message, cause);
        this.providerName = providerName;
        this.statusCode = statusCode;
        this.retryable = retryable;
    }

    public String getProviderName() {
        return providerName;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
