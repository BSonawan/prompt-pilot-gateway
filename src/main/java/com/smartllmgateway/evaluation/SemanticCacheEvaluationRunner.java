package com.smartllmgateway.evaluation;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartllmgateway.cache.CacheIsolationKeyBuilder;
import com.smartllmgateway.cache.CacheIsolationKeyBuilder.IsolationFingerprint;
import com.smartllmgateway.cache.EmbeddingProvider;
import com.smartllmgateway.cache.VectorMath;
import com.smartllmgateway.dto.ChatRequest;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Evaluates the Semantic Cache across 50 look-alike and equivalent question pairs
 * over multiple cosine similarity thresholds (0.70, 0.80, 0.85, 0.90, 0.95).
 */
@Component
public class SemanticCacheEvaluationRunner {

    public static final List<Double> DEFAULT_THRESHOLDS = List.of(0.70, 0.80, 0.85, 0.90, 0.95);

    private final EmbeddingProvider embeddingProvider;
    private final CacheIsolationKeyBuilder keyBuilder;
    private final ObjectMapper objectMapper;

    public SemanticCacheEvaluationRunner(
            @Qualifier("primaryEmbeddingProvider") EmbeddingProvider embeddingProvider,
            CacheIsolationKeyBuilder keyBuilder,
            ObjectMapper objectMapper) {
        this.embeddingProvider = embeddingProvider;
        this.keyBuilder = keyBuilder;
        this.objectMapper = objectMapper;
    }

    public List<SemanticCachePair> loadPairs(Path datasetPath) throws IOException {
        try (InputStream in = Files.newInputStream(datasetPath)) {
            return objectMapper.readValue(in, new TypeReference<>() {});
        }
    }

    public List<SemanticCacheThresholdResult> evaluate(List<SemanticCachePair> pairs, List<Double> thresholds) {
        List<EvaluatedPairScore> scoredPairs = new ArrayList<>(pairs.size());

        for (SemanticCachePair pair : pairs) {
            String modelA = pair.modelA() != null ? pair.modelA() : "gpt-4o-mini";
            String modelB = pair.modelB() != null ? pair.modelB() : "gpt-4o-mini";

            ChatRequest reqA = new ChatRequest(
                    "eval-user", modelA, pair.systemPromptA(), pair.questionA(),
                    pair.historyA(), null, null, true, null, null, 0.2, null
            );
            ChatRequest reqB = new ChatRequest(
                    "eval-user", modelB, pair.systemPromptB(), pair.questionB(),
                    pair.historyB(), null, null, true, null, null, 0.2, null
            );

            IsolationFingerprint fpA = keyBuilder.buildFingerprint("eval-user", modelA, reqA);
            IsolationFingerprint fpB = keyBuilder.buildFingerprint("eval-user", modelB, reqB);

            boolean isolationMatches = fpA.userKey().equals(fpB.userKey())
                    && fpA.model().equals(fpB.model())
                    && fpA.systemPromptHash().equals(fpB.systemPromptHash())
                    && fpA.chatHistoryHash().equals(fpB.chatHistoryHash())
                    && fpA.contextHash().equals(fpB.contextHash())
                    && fpA.generationParamsHash().equals(fpB.generationParamsHash());

            double similarity = 0.0;
            if (isolationMatches) {
                float[] vecA = embeddingProvider.embed(pair.questionA());
                float[] vecB = embeddingProvider.embed(pair.questionB());
                similarity = VectorMath.cosineSimilarity(vecA, vecB);
            }
            scoredPairs.add(new EvaluatedPairScore(pair, isolationMatches, similarity));
        }

        List<SemanticCacheThresholdResult> results = new ArrayList<>();
        for (double threshold : thresholds) {
            int tp = 0;
            int fp = 0;
            int fn = 0;
            int tn = 0;
            List<String> falseHits = new ArrayList<>();
            List<String> missedHits = new ArrayList<>();

            for (EvaluatedPairScore item : scoredPairs) {
                boolean predictedHit = item.isolationMatches() && item.similarity() >= threshold;
                boolean expectedHit = item.pair().expectedCacheHit();

                if (predictedHit && expectedHit) {
                    tp++;
                } else if (predictedHit) {
                    fp++;
                    falseHits.add(String.format(Locale.US,
                            "#%d [%s] sim=%.3f | \"%s\" vs \"%s\"",
                            item.pair().id(), item.pair().category(), item.similarity(),
                            item.pair().questionA(), item.pair().questionB()));
                } else if (expectedHit) {
                    fn++;
                    missedHits.add(String.format(Locale.US,
                            "#%d [%s] sim=%.3f (iso=%s) | \"%s\" vs \"%s\"",
                            item.pair().id(), item.pair().category(), item.similarity(),
                            item.isolationMatches(),
                            item.pair().questionA(), item.pair().questionB()));
                } else {
                    tn++;
                }
            }

            double precision = (tp + fp) == 0 ? 1.0 : round4((double) tp / (tp + fp));
            double recall = (tp + fn) == 0 ? 0.0 : round4((double) tp / (tp + fn));

            results.add(new SemanticCacheThresholdResult(
                    threshold, pairs.size(), tp, fp, fn, tn, precision, recall, falseHits, missedHits
            ));
        }
        return results;
    }

    public String formatMarkdownReport(List<SemanticCacheThresholdResult> results) {
        StringBuilder sb = new StringBuilder();
        sb.append("# Semantic Cache Threshold Evaluation Report\n\n");
        sb.append("- Embedding provider: `").append(embeddingProvider.getProviderName()).append("`\n");
        sb.append("- Total question pairs evaluated: **")
                .append(results.isEmpty() ? 0 : results.get(0).totalPairs()).append("**\n\n");
        sb.append("## Threshold Comparison\n\n");
        sb.append("| Threshold | Correct Hits (TP) | False Hits (FP) | Missed Equivalent (FN) | Correct Misses (TN) | Precision | Recall |\n");
        sb.append("|---|---|---|---|---|---|---|\n");

        for (SemanticCacheThresholdResult r : results) {
            sb.append(String.format(Locale.US,
                    "| %.2f | %d | %d | %d | %d | %.2f%% | %.2f%% |\n",
                    r.threshold(), r.truePositives(), r.falsePositives(),
                    r.falseNegatives(), r.trueNegatives(),
                    r.precision() * 100.0, r.recall() * 100.0));
        }

        sb.append("\n## False Cache Hits Observed by Threshold\n\n");
        for (SemanticCacheThresholdResult r : results) {
            sb.append(String.format(Locale.US, "### Threshold %.2f\n", r.threshold()));
            if (r.falseHitExamples().isEmpty()) {
                sb.append("- None (0 false cache hits)\n");
            } else {
                for (String ex : r.falseHitExamples()) {
                    sb.append("- FALSE HIT: ").append(ex).append('\n');
                }
            }
            if (!r.missedHitExamples().isEmpty()) {
                for (String ex : r.missedHitExamples()) {
                    sb.append("- MISSED EQUIVALENT: ").append(ex).append('\n');
                }
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    private double round4(double val) {
        return Math.round(val * 10000.0) / 10000.0;
    }

    private record EvaluatedPairScore(SemanticCachePair pair, boolean isolationMatches, double similarity) {
    }
}
