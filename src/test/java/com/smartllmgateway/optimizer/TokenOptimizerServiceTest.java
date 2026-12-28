package com.smartllmgateway.optimizer;

import com.smartllmgateway.config.GatewayProperties;
import com.smartllmgateway.dto.ChatMessage;
import com.smartllmgateway.dto.ChatRequest;
import com.smartllmgateway.dto.OptimizerOverridesDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenOptimizerServiceTest {

    private TokenOptimizerService optimizerService;

    @BeforeEach
    void setUp() {
        GatewayProperties props = new GatewayProperties();
        TokenCountingService countingService = new TokenCountingService();
        ChatHistoryOptimizer chatHistoryOptimizer = new ChatHistoryOptimizer();
        DocumentOptimizer documentOptimizer = new DocumentOptimizer();
        DuplicateTextOptimizer duplicateTextOptimizer = new DuplicateTextOptimizer();
        optimizerService = new TokenOptimizerService(
                countingService,
                new OptimizerConfigManager(props),
                chatHistoryOptimizer,
                documentOptimizer,
                duplicateTextOptimizer,
                new ResponseLengthOptimizer(),
                new TokenBudgetTrimmer(countingService, duplicateTextOptimizer, documentOptimizer)
        );
    }

    @Test
    void shouldMeasureActualPerTechniqueTokenReductionAndDisableCleanly() {
        String repeatedDoc = "Bucket4j implements the token bucket algorithm in Redis using Lettuce.\n\n"
                + "Bucket4j implements the token bucket algorithm in Redis using Lettuce.";
        String noiseDoc = "# Unrelated HR Handbook\nEmployees receive 20 days of annual leave per calendar year.";

        ChatRequest baseRequest = new ChatRequest(
                "user-1",
                "gpt-4o-mini",
                "You are a Java backend mentor.",
                "How does Bucket4j rate limiting work?",
                List.of(
                        new ChatMessage("user", "Hello, let us start studying distributed systems."),
                        new ChatMessage("assistant", "Sure, happy to help with distributed systems."),
                        new ChatMessage("user", "Can we discuss Spring Boot today?"),
                        new ChatMessage("assistant", "Yes, Spring Boot 3 is great."),
                        new ChatMessage("user", "Now let us talk about rate limiting."),
                        new ChatMessage("assistant", "Sure, ask your question.")
                ),
                List.of(repeatedDoc, noiseDoc),
                "Repeated context note.\n\nRepeated context note.",
                false,
                null,
                300,
                0.2,
                null
        );

        // Mode A: Optimizer OFF
        ChatRequest offReq = new ChatRequest(
                baseRequest.apiKey(), baseRequest.model(), baseRequest.systemPrompt(),
                baseRequest.prompt(), baseRequest.history(), baseRequest.documents(),
                baseRequest.context(), false, null, 300, 0.2,
                new OptimizerOverridesDto(false, null, null, null, null, null, null, null, null, null)
        );
        OptimizationResult offResult = optimizerService.optimize(offReq, "gpt-4o-mini");
        assertThat(offResult.tokensSaved()).isZero();
        assertThat(offResult.optimizedInputTokens()).isEqualTo(offResult.originalInputTokens());

        // Mode B: Optimizer ON
        OptimizationResult onResult = optimizerService.optimize(baseRequest, "gpt-4o-mini");
        assertThat(onResult.originalInputTokens()).isEqualTo(offResult.originalInputTokens());
        assertThat(onResult.optimizedInputTokens()).isLessThan(onResult.originalInputTokens());
        assertThat(onResult.tokensSaved()).isPositive();
        assertThat(onResult.tokenReductionPercentage()).isGreaterThan(10.0);
        assertThat(onResult.historyTokensSaved()).isPositive();
        assertThat(onResult.documentTokensSaved()).isPositive();
        assertThat(onResult.duplicateTokensSaved()).isPositive();
        assertThat(onResult.maxOutputTokens()).isEqualTo(300);
    }

    @Test
    void shouldHonestlyReportTokenIncreaseWhenAppendingPromptDirectiveToShortInput() {
        ChatRequest tinyReq = new ChatRequest(
                "user-1", "gpt-4o-mini", "", "Hi",
                List.of(), List.of(), null, false, null, 128, 0.2,
                new OptimizerOverridesDto(true, false, false, false, true, 4, 3, 128, null, true)
        );
        OptimizationResult result = optimizerService.optimize(tinyReq, "gpt-4o-mini");
        assertThat(result.tokenIncreaseDetected()).isTrue();
        assertThat(result.tokensSaved()).isNegative();
        assertThat(result.tokenReductionPercentage()).isNegative();
        assertThat(result.details().notes()).anyMatch(n -> n.contains("increased"));
    }

    @Test
    void shouldHonorOptimizerOverrideMaxOutputTokensOverTopLevelRequestAndGlobalDefault() {
        ChatRequest reqWithBoth = new ChatRequest(
                "user-1", "gpt-4o-mini", "You are concise.", "Explain rate limiting.",
                List.of(), List.of(), null, false, null, 400, 0.2,
                new OptimizerOverridesDto(true, false, false, false, true, 4, 3, 128, null, true)
        );

        OptimizationResult overridden = optimizerService.optimize(reqWithBoth, "gpt-4o-mini");
        assertThat(overridden.maxOutputTokens()).isEqualTo(128);
        assertThat(overridden.details().configuredMaxOutputTokens()).isEqualTo(128);
        assertThat(overridden.systemPrompt()).contains("maximum 128 tokens");

        ChatRequest reqWithoutOverrideMax = new ChatRequest(
                "user-1", "gpt-4o-mini", "You are concise.", "Explain rate limiting.",
                List.of(), List.of(), null, false, null, 400, 0.2,
                new OptimizerOverridesDto(true, false, false, false, true, 4, 3, null, null, false)
        );

        OptimizationResult fallbackToRequest = optimizerService.optimize(reqWithoutOverrideMax, "gpt-4o-mini");
        assertThat(fallbackToRequest.maxOutputTokens()).isEqualTo(400);
        assertThat(fallbackToRequest.details().configuredMaxOutputTokens()).isEqualTo(400);
    }

    @Test
    void shouldEnforceMaxInputTokensBudgetWithoutCuttingProtectedPartsAndRejectWhenImpossible() {
        String codeBlock = """
                ```java
                int limit = 20;
                ```""";

        ChatRequest withinTrimmableBudget = new ChatRequest(
                "user-1",
                "gpt-4o-mini",
                "System rule: be accurate.",
                "How is the limit configured?",
                List.of(
                        new ChatMessage("user", "[IMPORTANT] Keep limit parameter in answer."),
                        new ChatMessage("user", "Unrelated chit chat about office snacks and weather.")
                ),
                List.of(
                        "Guide snippet:\n\n" + codeBlock,
                        "Cafeteria menu lists pasta and sandwiches for Wednesday lunch."
                ),
                "Verbose non-essential background context describing hallway paint colors, chairs, tables, "
                        + "desks, monitors, printers, and break room appliances across floors one through five.",
                false,
                null,
                256,
                0.2,
                new OptimizerOverridesDto(true, true, true, true, true, 4, 3, 256, 80, false)
        );

        OptimizationResult trimmed = optimizerService.optimize(withinTrimmableBudget, "gpt-4o-mini");
        assertThat(trimmed.originalInputTokens()).isGreaterThan(80);
        assertThat(trimmed.optimizedInputTokens()).isLessThanOrEqualTo(80);
        assertThat(trimmed.budgetTokensSaved()).isPositive();
        assertThat(trimmed.tokensSaved()).isEqualTo(trimmed.originalInputTokens() - trimmed.optimizedInputTokens());
        assertThat(trimmed.systemPrompt()).isEqualTo("System rule: be accurate.");
        assertThat(trimmed.userPrompt()).isEqualTo("How is the limit configured?");
        assertThat(trimmed.history()).anyMatch(m -> "[IMPORTANT] Keep limit parameter in answer.".equals(m.content()));
        assertThat(String.join("\n", trimmed.documents())).contains(codeBlock);

        ChatRequest impossibleBudgetReq = new ChatRequest(
                "user-1",
                "gpt-4o-mini",
                "System rule: never skip compliance steps or security checks.",
                "Explain how compliance checks guard every downstream API call.",
                List.of(new ChatMessage("user", "[IMPORTANT] Preserve full compliance protocol.")),
                List.of(codeBlock),
                null,
                false,
                null,
                256,
                0.2,
                new OptimizerOverridesDto(true, true, true, true, true, 4, 3, 256, 20, false)
        );

        assertThatThrownBy(() -> optimizerService.optimize(impossibleBudgetReq, "gpt-4o-mini"))
                .isInstanceOf(com.smartllmgateway.exception.TokenBudgetExceededException.class)
                .hasMessageContaining("maxInputTokens budget of 20");
    }
}
