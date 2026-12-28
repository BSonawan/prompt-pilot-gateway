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
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Standalone CLI runner for Feature 10: 50-prompt Mode A (Optimizer OFF) vs Mode B (Optimizer ON) Evaluation.
 * Uses real LLM API credentials when OPENAI_API_KEY or GEMINI_API_KEY is exported; otherwise clearly
 * marks the live real-model section as NOT RUN and computes deterministic JTokkit input measurements.
 */
public class RealModelOptimizerEvalCli {

    public static void main(String[] args) throws Exception {
        Path datasetPath = Path.of(args.length > 0 ? args[0] : "evaluation/data/optimizer_50_prompts.json");
        Path reportPath = Path.of(args.length > 1 ? args[1] : "evaluation/reports/optimizer-evaluation-report.md");

        GatewayProperties props = createPropertiesFromEnv();
        ModelPricingProperties pricingProps = createDefaultPricing();

        TokenCountingService countingService = new TokenCountingService();
        ChatHistoryOptimizer chatHistoryOptimizer = new ChatHistoryOptimizer();
        DocumentOptimizer documentOptimizer = new DocumentOptimizer();
        DuplicateTextOptimizer duplicateTextOptimizer = new DuplicateTextOptimizer();
        TokenOptimizerService optimizerService = new TokenOptimizerService(
                countingService,
                new OptimizerConfigManager(props),
                chatHistoryOptimizer,
                documentOptimizer,
                duplicateTextOptimizer,
                new ResponseLengthOptimizer(),
                new TokenBudgetTrimmer(countingService, duplicateTextOptimizer, documentOptimizer)
        );

        RestClient.Builder restClientBuilder = RestClient.builder();
        OpenAICompatibleLLMProvider openAiProvider = new OpenAICompatibleLLMProvider(props, restClientBuilder);
        GeminiLLMProvider geminiProvider = new GeminiLLMProvider(props, restClientBuilder);

        RealModelOptimizerEvaluationRunner runner = new RealModelOptimizerEvaluationRunner(
                optimizerService,
                countingService,
                new PricingCalculator(pricingProps),
                openAiProvider,
                geminiProvider,
                new ObjectMapper()
        );

        List<OptimizerPromptSample> samples = runner.loadSamples(datasetPath);
        RealModelOptimizerEvaluationRunner.OptimizerBenchmarkSummary summary =
                runner.evaluateWithLiveProviderIfConfigured(samples);

        String markdown = runner.formatMarkdownReport(summary);
        Files.createDirectories(reportPath.getParent());
        Files.writeString(reportPath, markdown);
        System.out.println(markdown);
        System.out.println("Saved report to: " + reportPath.toAbsolutePath());
    }

    private static GatewayProperties createPropertiesFromEnv() {
        GatewayProperties props = new GatewayProperties();
        String openAiKey = System.getenv("OPENAI_API_KEY");
        if (openAiKey != null) {
            props.getProviders().getPrimary().setApiKey(openAiKey);
        }
        String openAiUrl = System.getenv("OPENAI_BASE_URL");
        if (openAiUrl != null && !openAiUrl.isBlank()) {
            props.getProviders().getPrimary().setBaseUrl(openAiUrl);
        }
        String openAiModel = System.getenv("OPENAI_MODEL");
        if (openAiModel != null && !openAiModel.isBlank()) {
            props.getProviders().getPrimary().setModel(openAiModel);
        }
        String geminiKey = System.getenv("GEMINI_API_KEY");
        if (geminiKey != null) {
            props.getProviders().getBackup().setApiKey(geminiKey);
        }
        String geminiModel = System.getenv("GEMINI_MODEL");
        if (geminiModel != null && !geminiModel.isBlank()) {
            props.getProviders().getBackup().setModel(geminiModel);
        }
        return props;
    }

    private static ModelPricingProperties createDefaultPricing() {
        ModelPricingProperties pricing = new ModelPricingProperties();
        ModelPricingProperties.ModelPrice gpt4oMini = new ModelPricingProperties.ModelPrice();
        gpt4oMini.setInputCostPerMillionUsd(new BigDecimal("0.15"));
        gpt4oMini.setOutputCostPerMillionUsd(new BigDecimal("0.60"));
        pricing.getModels().put("gpt-4o-mini", gpt4oMini);

        ModelPricingProperties.ModelPrice geminiFlash = new ModelPricingProperties.ModelPrice();
        geminiFlash.setInputCostPerMillionUsd(new BigDecimal("0.10"));
        geminiFlash.setOutputCostPerMillionUsd(new BigDecimal("0.40"));
        pricing.getModels().put("gemini-2.0-flash", geminiFlash);
        return pricing;
    }
}
