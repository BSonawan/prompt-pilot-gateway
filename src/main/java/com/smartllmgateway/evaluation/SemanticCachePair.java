package com.smartllmgateway.evaluation;

import com.smartllmgateway.dto.ChatMessage;

import java.util.List;

/**
 * Represents one question pair in the 50-pair Semantic Cache Evaluation benchmark.
 */
public record SemanticCachePair(
        int id,
        String category,
        String questionA,
        String questionB,
        String systemPromptA,
        String systemPromptB,
        String modelA,
        String modelB,
        List<ChatMessage> historyA,
        List<ChatMessage> historyB,
        boolean expectedCacheHit,
        String rationale
) {
}
