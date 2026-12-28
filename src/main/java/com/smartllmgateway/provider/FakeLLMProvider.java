package com.smartllmgateway.provider;

import com.smartllmgateway.exception.InvalidProviderResponseException;
import com.smartllmgateway.exception.LlmProviderException;
import com.smartllmgateway.exception.ProviderRateLimitException;
import com.smartllmgateway.exception.ProviderTimeoutException;
import com.smartllmgateway.optimizer.TokenCountingService;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Deterministic mock/test LLMProvider used for automated tests and zero-key local runs.
 * Supports programmable failure modes (timeout, rate limit, invalid response, server error)
 * to thoroughly exercise the Resilience4j circuit breaker and backup failover.
 */
public class FakeLLMProvider implements LLMProvider {

    public enum FailureMode {
        NONE,
        TIMEOUT,
        RATE_LIMIT,
        INVALID_RESPONSE,
        SERVER_ERROR
    }

    private final String providerName;
    private final String defaultModel;
    private final TokenCountingService tokenCountingService;

    private final AtomicReference<FailureMode> failureMode = new AtomicReference<>(FailureMode.NONE);
    private final AtomicLong artificialDelayMs = new AtomicLong(0L);
    private final AtomicInteger invocationCount = new AtomicInteger(0);

    public FakeLLMProvider(String providerName, String defaultModel, TokenCountingService tokenCountingService) {
        this.providerName = providerName;
        this.defaultModel = defaultModel;
        this.tokenCountingService = tokenCountingService;
    }

    @Override
    public String getProviderName() {
        return providerName;
    }

    @Override
    public String getDefaultModel() {
        return defaultModel;
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public LLMResponse generate(LLMRequest request) {
        invocationCount.incrementAndGet();

        long delay = artificialDelayMs.get();
        if (delay > 0) {
            try {
                Thread.sleep(delay);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }

        switch (failureMode.get()) {
            case TIMEOUT -> throw new ProviderTimeoutException(providerName, "Simulated timeout from " + providerName);
            case RATE_LIMIT -> throw new ProviderRateLimitException(providerName, "Simulated 429 rate limit from " + providerName);
            case INVALID_RESPONSE -> throw new InvalidProviderResponseException(providerName, "Simulated malformed JSON from " + providerName);
            case SERVER_ERROR -> throw new LlmProviderException(providerName, 503, true, "Simulated 503 service unavailable from " + providerName);
            case NONE -> {
                // proceed normally
            }
        }

        String model = (request.model() != null && !request.model().isBlank()) ? request.model() : defaultModel;
        int inputTokens = tokenCountingService.countPromptTokens(
                request.systemPrompt(),
                request.history(),
                request.documents(),
                request.context(),
                request.userPrompt(),
                model
        );

        String answer = buildDeterministicAnswer(request, model);
        if (request.maxOutputTokens() != null && request.maxOutputTokens() > 0) {
            answer = enforceApproxMaxTokens(answer, request.maxOutputTokens());
        }

        int outputTokens = tokenCountingService.countTextTokens(answer, model);
        return new LLMResponse(
                answer,
                model,
                providerName,
                inputTokens,
                outputTokens,
                inputTokens + outputTokens
        );
    }

    private String buildDeterministicAnswer(LLMRequest request, String model) {
        StringBuilder sb = new StringBuilder();
        sb.append("[").append(providerName).append(" | ").append(model).append("] ");
        sb.append("Answer to \"").append(request.userPrompt()).append("\": ");
        if (request.documents() != null && !request.documents().isEmpty()) {
            sb.append("Using ").append(request.documents().size()).append(" relevant document section(s). ");
        }
        if (request.history() != null && !request.history().isEmpty()) {
            sb.append("With ").append(request.history().size()).append(" history message(s) in context. ");
        }
        sb.append("This response was generated deterministically by ").append(providerName)
                .append(" for testing and local verification without external API charges.");
        return sb.toString();
    }

    private String enforceApproxMaxTokens(String answer, int maxTokens) {
        // Trim cleanly by words if maxTokens is very small so output token control is observable
        String[] words = answer.split("\\s+");
        int maxWords = Math.max(4, (int) Math.floor(maxTokens * 0.75));
        if (words.length <= maxWords) {
            return answer;
        }
        StringBuilder trimmed = new StringBuilder();
        for (int i = 0; i < maxWords; i++) {
            if (i > 0) {
                trimmed.append(' ');
            }
            trimmed.append(words[i]);
        }
        return trimmed.toString();
    }

    public void setFailureMode(FailureMode mode) {
        this.failureMode.set(mode == null ? FailureMode.NONE : mode);
    }

    public FailureMode getFailureMode() {
        return failureMode.get();
    }

    public void setArtificialDelayMs(long delayMs) {
        this.artificialDelayMs.set(Math.max(0L, delayMs));
    }

    public int getInvocationCount() {
        return invocationCount.get();
    }

    public void resetCountersAndFailures() {
        failureMode.set(FailureMode.NONE);
        artificialDelayMs.set(0L);
        invocationCount.set(0);
    }
}
