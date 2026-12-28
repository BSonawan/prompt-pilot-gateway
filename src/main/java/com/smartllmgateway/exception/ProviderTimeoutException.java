package com.smartllmgateway.exception;

/**
 * Thrown when an upstream LLM provider times out before returning a response.
 */
public class ProviderTimeoutException extends LlmProviderException {

    public ProviderTimeoutException(String providerName, String message, Throwable cause) {
        super(providerName, 504, true, message, cause);
    }

    public ProviderTimeoutException(String providerName, String message) {
        super(providerName, 504, true, message);
    }
}
