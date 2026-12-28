package com.smartllmgateway.circuitbreaker;

import com.smartllmgateway.optimizer.TokenCountingService;
import com.smartllmgateway.provider.FakeLLMProvider;
import com.smartllmgateway.provider.LLMRequest;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LlmCircuitBreakerServiceTest {

    @Test
    void shouldTransitionClosedToOpenToHalfOpenAndRecoverToPrimary() throws InterruptedException {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(4)
                .minimumNumberOfCalls(4)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofMillis(250))
                .permittedNumberOfCallsInHalfOpenState(2)
                .automaticTransitionFromOpenToHalfOpenEnabled(false)
                .build();

        CircuitBreakerRegistry registry = CircuitBreakerRegistry.of(config);
        LlmCircuitBreakerService cbService = new LlmCircuitBreakerService(registry);

        TokenCountingService counting = new TokenCountingService();
        FakeLLMProvider primary = new FakeLLMProvider("fake-primary", "gpt-4o-mini", counting);
        FakeLLMProvider backup = new FakeLLMProvider("fake-backup", "gemini-2.0-flash", counting);

        LLMRequest req = new LLMRequest("req-1", "gpt-4o-mini", "", List.of(), List.of(), null, "Hello", 100, 0.2);

        // 1. Starts CLOSED -> Primary succeeds
        assertThat(cbService.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        var res1 = cbService.executeWithFallback(primary, backup, req);
        assertThat(res1.backupProviderUsed()).isFalse();
        assertThat(res1.response().providerName()).isEqualTo("fake-primary");

        // 2. Make Primary fail -> switches to Backup and trips circuit to OPEN
        primary.setFailureMode(FakeLLMProvider.FailureMode.TIMEOUT);
        for (int i = 0; i < 4; i++) {
            var failRes = cbService.executeWithFallback(primary, backup, req);
            assertThat(failRes.backupProviderUsed()).isTrue();
            assertThat(failRes.response().providerName()).isEqualTo("fake-backup");
        }
        assertThat(cbService.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        // 3. While OPEN, Primary must NOT even be invoked -> routed immediately to Backup
        int callsBeforeOpenCall = primary.getInvocationCount();
        var openRes = cbService.executeWithFallback(primary, backup, req);
        assertThat(openRes.backupProviderUsed()).isTrue();
        assertThat(openRes.circuitBreakerState()).isEqualTo("OPEN");
        assertThat(primary.getInvocationCount()).isEqualTo(callsBeforeOpenCall);

        // 4. Wait for recovery timeout -> HALF_OPEN test calls succeed -> transitions back to CLOSED!
        Thread.sleep(320);
        primary.setFailureMode(FakeLLMProvider.FailureMode.NONE);

        var halfOpen1 = cbService.executeWithFallback(primary, backup, req);
        assertThat(halfOpen1.backupProviderUsed()).isFalse();
        assertThat(halfOpen1.response().providerName()).isEqualTo("fake-primary");

        var halfOpen2 = cbService.executeWithFallback(primary, backup, req);
        assertThat(halfOpen2.backupProviderUsed()).isFalse();
        assertThat(cbService.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void shouldReturnFromHalfOpenBackToOpenIfPrimaryStillFails() throws InterruptedException {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowSize(2)
                .minimumNumberOfCalls(2)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofMillis(200))
                .permittedNumberOfCallsInHalfOpenState(1)
                .build();

        LlmCircuitBreakerService cbService = new LlmCircuitBreakerService(CircuitBreakerRegistry.of(config));
        TokenCountingService counting = new TokenCountingService();
        FakeLLMProvider primary = new FakeLLMProvider("fake-primary", "gpt-4o-mini", counting);
        FakeLLMProvider backup = new FakeLLMProvider("fake-backup", "gemini-2.0-flash", counting);
        LLMRequest req = new LLMRequest("req-2", "gpt-4o-mini", "", List.of(), List.of(), null, "Hello", 100, 0.2);

        primary.setFailureMode(FakeLLMProvider.FailureMode.SERVER_ERROR);
        cbService.executeWithFallback(primary, backup, req);
        cbService.executeWithFallback(primary, backup, req);
        assertThat(cbService.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        Thread.sleep(260);
        // Primary STILL fails during HALF_OPEN probe -> trips back to OPEN
        var halfOpenFail = cbService.executeWithFallback(primary, backup, req);
        assertThat(halfOpenFail.backupProviderUsed()).isTrue();
        assertThat(cbService.getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }
}
