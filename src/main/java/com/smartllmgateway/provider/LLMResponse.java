package com.smartllmgateway.provider;

/**
 * Normalized response returned by any LLMProvider implementation.
 * Provider-reported token counts are null when an upstream API omits usage metadata.
 */
public record LLMResponse(
        String content,
        String modelUsed,
        String providerName,
        Integer providerInputTokens,
        Integer providerOutputTokens,
        Integer providerTotalTokens
) {
}
