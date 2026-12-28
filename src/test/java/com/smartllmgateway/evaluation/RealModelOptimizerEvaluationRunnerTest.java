package com.smartllmgateway.evaluation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartllmgateway.config.GatewayProperties;
import com.smartllmgateway.config.ModelPricingProperties;
import com.smartllmgateway.optimizer.ChatHistoryOptimizer;
import com.smartllmgateway.optimizer.DocumentOptimizer;
import com.smartllmgateway.optimizer.DuplicateTextOptimizer;
import com.smartllmgateway.optimizer.OptimizerConfigManager;
import com.smartllmgateway.optimizer.ResponseLengthOptimizer;
import com.smartllmgateway.optimizer.TokenBudgetTrimmer;
import com.smartllmgateway.optimizer.TokenCountingService;
import com.smartllmgateway.optimizer.TokenOptimizerService;
import com.smartllmgateway.provider.GeminiLLMProvider;
import com.smartllmgateway.provider.OpenAICompatibleLLMProvider;
import com.smartllmgateway.statistics.PricingCalculator;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RealModelOptimizerEvaluationRunnerTest {

    @Test
    void shouldMeasure50PromptsOffVsOnAndPreserveAllCodeAndKeywords() throws Exception {
        GatewayProperties props = new GatewayProperties();
        TokenCountingService counting = new TokenCountingService();
        ChatHistoryOptimizer chatHistoryOptimizer = new ChatHistoryOptimizer();
        DocumentOptimizer documentOptimizer = new DocumentOptimizer();
        DuplicateTextOptimizer duplicateTextOptimizer = new DuplicateTextOptimizer();
        TokenOptimizerService optimizerService = new TokenOptimizerService(
                counting,
                new OptimizerConfigManager(props),
                chatHistoryOptimizer,
                documentOptimizer,
                duplicateTextOptimizer,
                new ResponseLengthOptimizer(),
                new TokenBudgetTrimmer(counting, duplicateTextOptimizer, documentOptimizer)
        );

        RealModelOptimizerEvaluationRunner runner = new RealModelOptimizerEvaluationRunner(
                optimizerService,
                counting,
                new PricingCalculator(new ModelPricingProperties()),
                new OpenAICompatibleLLMProvider(props, RestClient.builder()),
                new GeminiLLMProvider(props, RestClient.builder()),
                new ObjectMapper()
        );

        List<OptimizerPromptSample> samples = runner.loadSamples(Path.of("evaluation/data/optimizer_50_prompts.json"));
        assertThat(samples).hasSize(50);

        var summary = runner.evaluateOfflineTokenization(samples, "gpt-4o-mini");
        assertThat(summary.liveModelExecuted()).isFalse();
        assertThat(summary.liveModelStatus()).contains("NOT RUN");
        assertThat(summary.modeBInputTokens()).isLessThan(summary.modeAInputTokens());
        assertThat(summary.inputTokensSaved()).isPositive();
        assertThat(summary.damagedCount()).isZero();
        assertThat(summary.preservedCount()).isEqualTo(50);
    }
}
