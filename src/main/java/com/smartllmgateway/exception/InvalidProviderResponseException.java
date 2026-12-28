package com.smartllmgateway.exception;

/**
 * Thrown when an upstream LLM provider returns malformed, empty, or unexpected response data.
 */
public class InvalidProviderResponseException extends LlmProviderException {

    public InvalidProviderResponseException(String providerName, String message) {
        super(providerName, 502, true, message);
    }

    public InvalidProviderResponseException(String providerName, String message, Throwable cause) {
        super(providerName, 502, true, message, cause);
    }
}
