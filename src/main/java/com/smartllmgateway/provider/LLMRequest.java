package com.smartllmgateway.provider;

import com.smartllmgateway.dto.ChatMessage;

import java.util.List;

/**
 * Normalized request passed to any LLMProvider implementation.
 */
public record LLMRequest(
        String requestId,
        String model,
        String systemPrompt,
        List<ChatMessage> history,
        List<String> documents,
        String context,
        String userPrompt,
        Integer maxOutputTokens,
        Double temperature
) {
}
