package com.smartllmgateway.exception;

/**
 * Thrown when input prompt components still exceed the configured maxInputTokens budget
 * after all unprotected context, document prose, and non-important history turns are trimmed.
 * Mapped to HTTP 422 Unprocessable Entity by GlobalExceptionHandler.
 */
public class TokenBudgetExceededException extends RuntimeException {

    private final int requiredProtectedTokens;
    private final int maxInputTokens;

    public TokenBudgetExceededException(int requiredProtectedTokens, int maxInputTokens) {
        super("Input requires " + requiredProtectedTokens + " tokens after trimming, which exceeds the configured maxInputTokens budget of "
                + maxInputTokens + ". Protected content (system instructions, [IMPORTANT] messages, code blocks, and the latest question) cannot be cut.");
        this.requiredProtectedTokens = requiredProtectedTokens;
        this.maxInputTokens = maxInputTokens;
    }

    public int getRequiredProtectedTokens() {
        return requiredProtectedTokens;
    }

    public int getMaxInputTokens() {
        return maxInputTokens;
    }
}
