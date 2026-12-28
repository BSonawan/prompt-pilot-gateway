package com.smartllmgateway.optimizer;

import com.smartllmgateway.dto.ChatMessage;
import com.smartllmgateway.dto.OptimizationDetailsDto;

import java.util.List;

/**
 * Full output produced by TokenOptimizerService, including optimized prompt inputs
 * and exact per-stage measured token accounting.
 */
public record OptimizationResult(
        String tokenizerName,
        String systemPrompt,
        List<ChatMessage> history,
        List<String> documents,
        String context,
        String userPrompt,
        Integer maxOutputTokens,
        int originalInputTokens,
        int optimizedInputTokens,
        int tokensSaved,
        double tokenReductionPercentage,
        int historyTokensSaved,
        int documentTokensSaved,
        int duplicateTokensSaved,
        int responseLengthTokensDelta,
        int budgetTokensSaved,
        boolean tokenIncreaseDetected,
        OptimizationDetailsDto details
) {
}
