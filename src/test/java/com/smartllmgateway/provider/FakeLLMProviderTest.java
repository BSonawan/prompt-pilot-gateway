package com.smartllmgateway.provider;

import com.smartllmgateway.exception.InvalidProviderResponseException;
import com.smartllmgateway.exception.LlmProviderException;
import com.smartllmgateway.exception.ProviderRateLimitException;
import com.smartllmgateway.exception.ProviderTimeoutException;
import com.smartllmgateway.optimizer.TokenCountingService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FakeLLMProviderTest {

    @Test
    void shouldGenerateDeterministicResponseAndSimulateAllFailureModes() {
        FakeLLMProvider provider = new FakeLLMProvider("fake-primary", "gpt-4o-mini", new TokenCountingService());
        LLMRequest req = new LLMRequest("req-1", "gpt-4o-mini", "System", List.of(), List.of("doc"), null, "Explain Java", 64, 0.2);

        LLMResponse ok = provider.generate(req);
        assertThat(ok.content()).contains("fake-primary").contains("Explain Java");
        assertThat(ok.providerInputTokens()).isPositive();
        assertThat(ok.providerOutputTokens()).isPositive();
        assertThat(ok.providerTotalTokens()).isEqualTo(ok.providerInputTokens() + ok.providerOutputTokens());

        provider.setFailureMode(FakeLLMProvider.FailureMode.TIMEOUT);
        assertThatThrownBy(() -> provider.generate(req)).isInstanceOf(ProviderTimeoutException.class);

        provider.setFailureMode(FakeLLMProvider.FailureMode.RATE_LIMIT);
        assertThatThrownBy(() -> provider.generate(req)).isInstanceOf(ProviderRateLimitException.class);

        provider.setFailureMode(FakeLLMProvider.FailureMode.INVALID_RESPONSE);
        assertThatThrownBy(() -> provider.generate(req)).isInstanceOf(InvalidProviderResponseException.class);

        provider.setFailureMode(FakeLLMProvider.FailureMode.SERVER_ERROR);
        assertThatThrownBy(() -> provider.generate(req)).isInstanceOf(LlmProviderException.class);
    }
}
