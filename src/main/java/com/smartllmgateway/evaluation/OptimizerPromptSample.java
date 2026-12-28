package com.smartllmgateway.evaluation;

import com.smartllmgateway.dto.ChatMessage;

import java.util.List;

/**
 * Single prompt sample in the 50-prompt Optimizer Evaluation benchmark.
 */
public record OptimizerPromptSample(
        int id,
        String category,
        String systemPrompt,
        String prompt,
        List<ChatMessage> history,
        List<String> documents,
        String context,
        List<String> requiredCodeOrKeywords
) {
}
