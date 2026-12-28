package com.smartllmgateway.provider;

/**
 * Common abstraction for all LLM backends (Fake, OpenAI-compatible, Gemini, etc.).
 * New providers can be added by implementing this interface without modifying gateway orchestration.
 */
public interface LLMProvider {

    /**
     * Unique provider identifier (e.g. "fake-primary", "openai-compatible", "gemini").
     */
    String getProviderName();

    /**
     * Default model identifier used when the caller omits a model.
     */
    String getDefaultModel();

    /**
     * Indicates whether credentials/configuration are present for real invocations.
     */
    boolean isAvailable();

    /**
     * Sends a normalized completion request and returns text plus provider-reported token usage.
     */
    LLMResponse generate(LLMRequest request);
}
