package com.smartllmgateway.optimizer;

import org.springframework.stereotype.Component;

/**
 * Technique D: Response Length Control.
 * Resolves the effective maxOutputTokens limit passed to the LLM provider
 * and optionally adds an explicit concise-response directive when configured.
 */
@Component
public class ResponseLengthOptimizer {

    public ResponseLengthOutput apply(
            String systemPrompt,
            Integer requestedMaxTokens,
            int defaultMaxOutputTokens,
            boolean appendConcisePromptInstruction) {

        int effectiveMaxTokens = requestedMaxTokens != null ? requestedMaxTokens : defaultMaxOutputTokens;
        if (!appendConcisePromptInstruction) {
            return new ResponseLengthOutput(systemPrompt, effectiveMaxTokens);
        }

        String directive = "Keep your answer clear and concise (maximum " + effectiveMaxTokens + " tokens).";
        if (systemPrompt == null || systemPrompt.isBlank()) {
            return new ResponseLengthOutput(directive, effectiveMaxTokens);
        }
        if (systemPrompt.contains("maximum " + effectiveMaxTokens + " tokens")) {
            return new ResponseLengthOutput(systemPrompt, effectiveMaxTokens);
        }
        return new ResponseLengthOutput(systemPrompt.trim() + "\n" + directive, effectiveMaxTokens);
    }

    public record ResponseLengthOutput(String updatedSystemPrompt, int effectiveMaxOutputTokens) {
    }
}
