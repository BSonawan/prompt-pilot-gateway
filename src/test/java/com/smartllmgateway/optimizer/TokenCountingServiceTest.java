package com.smartllmgateway.optimizer;

import com.smartllmgateway.dto.ChatMessage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TokenCountingServiceTest {

    private final TokenCountingService countingService = new TokenCountingService();

    @Test
    void shouldHandleZeroTokenAndNullInputsSafely() {
        assertThat(countingService.countTextTokens(null, "gpt-4o-mini")).isZero();
        assertThat(countingService.countTextTokens("", "gpt-4o-mini")).isZero();
        assertThat(countingService.countPromptTokens(null, List.of(), List.of(), null, "", "gpt-4o-mini")).isZero();
        assertThat(countingService.calculateReductionPercentage(0, 0)).isZero();
    }

    @Test
    void shouldSelectModelCompatibleTokenizerAndCalculateReductionPercentage() {
        assertThat(countingService.selectTokenizer("gpt-4o-mini").name()).isEqualTo("JTOK_O200K_BASE");
        assertThat(countingService.selectTokenizer("gpt-4").name()).isEqualTo("JTOK_CL100K_BASE");

        int tokens = countingService.countPromptTokens(
                "You are a Java mentor.",
                List.of(new ChatMessage("user", "Explain Spring Boot.")),
                List.of(),
                null,
                "Explain token bucket rate limiting.",
                "gpt-4o-mini"
        );
        assertThat(tokens).isGreaterThan(15);
        assertThat(countingService.calculateReductionPercentage(100, 40)).isEqualTo(60.0);
        // Negative reduction indicates optimization increased tokens
        assertThat(countingService.calculateReductionPercentage(20, 30)).isEqualTo(-50.0);
    }
}
