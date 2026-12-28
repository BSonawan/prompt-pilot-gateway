package com.smartllmgateway.circuitbreaker;

import com.smartllmgateway.provider.LLMProvider;
import com.smartllmgateway.provider.LLMRequest;
import com.smartllmgateway.provider.LLMResponse;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.function.Supplier;

/**
 * Wraps the primary LLMProvider in a Resilience4j CircuitBreaker and routes
 * automatically to the backup LLMProvider when the primary fails or the circuit is OPEN.
 */
@Service
public class LlmCircuitBreakerService {

    public static final String CIRCUIT_BREAKER_NAME = "primaryLlm";
    private static final Logger log = LoggerFactory.getLogger(LlmCircuitBreakerService.class);

    private final CircuitBreaker circuitBreaker;

    public LlmCircuitBreakerService(CircuitBreakerRegistry circuitBreakerRegistry) {
        this.circuitBreaker = circuitBreakerRegistry.circuitBreaker(CIRCUIT_BREAKER_NAME);
        this.circuitBreaker.getEventPublisher().onStateTransition(event ->
                log.warn("CircuitBreaker [{}] transitioned from {} to {}",
                        CIRCUIT_BREAKER_NAME,
                        event.getStateTransition().getFromState(),
                        event.getStateTransition().getToState()));
    }

    public CircuitCallResult executeWithFallback(
            LLMProvider primaryProvider,
            LLMProvider backupProvider,
            LLMRequest request) {

        Supplier<LLMResponse> guardedPrimaryCall = CircuitBreaker.decorateSupplier(
                circuitBreaker,
                () -> primaryProvider.generate(request)
        );

        try {
            LLMResponse primaryResponse = guardedPrimaryCall.get();
            return new CircuitCallResult(
                    primaryResponse,
                    false,
                    circuitBreaker.getState().name()
            );
        } catch (CallNotPermittedException openEx) {
            log.warn("CircuitBreaker [{}] is {}. Routing directly to backup provider [{}].",
                    CIRCUIT_BREAKER_NAME, circuitBreaker.getState(), backupProvider.getProviderName());
            LLMResponse backupResponse = backupProvider.generate(request);
            return new CircuitCallResult(
                    backupResponse,
                    true,
                    circuitBreaker.getState().name()
            );
        } catch (RuntimeException primaryFailure) {
            log.warn("Primary provider [{}] failed ({}). Switching to backup provider [{}]. Circuit state: {}",
                    primaryProvider.getProviderName(),
                    primaryFailure.getMessage(),
                    backupProvider.getProviderName(),
                    circuitBreaker.getState());
            LLMResponse backupResponse = backupProvider.generate(request);
            return new CircuitCallResult(
                    backupResponse,
                    true,
                    circuitBreaker.getState().name()
            );
        }
    }

    public CircuitBreaker.State getState() {
        return circuitBreaker.getState();
    }

    public CircuitBreaker.Metrics getMetrics() {
        return circuitBreaker.getMetrics();
    }

    public CircuitBreakerConfig getConfig() {
        return circuitBreaker.getCircuitBreakerConfig();
    }

    public void reset() {
        circuitBreaker.reset();
    }

    public record CircuitCallResult(
            LLMResponse response,
            boolean backupProviderUsed,
            String circuitBreakerState
    ) {
    }
}
