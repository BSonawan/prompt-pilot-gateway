package com.smartllmgateway.exception;

/**
 * Thrown when an upstream LLM provider returns HTTP 429 Too Many Requests.
 */
public class ProviderRateLimitException extends LlmProviderException {

    public ProviderRateLimitException(String providerName, String message) {
        super(providerName, 429, true, message);
    }
}
