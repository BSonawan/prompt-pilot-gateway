package com.smartllmgateway.evaluation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartllmgateway.cache.CacheIsolationKeyBuilder;
import com.smartllmgateway.cache.LocalHashingEmbeddingProvider;
import com.smartllmgateway.config.GatewayProperties;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Standalone CLI runner for Feature 9: 50-pair Semantic Cache Threshold Evaluation.
 */
public class SemanticCacheEvalCli {

    public static void main(String[] args) throws Exception {
        Path datasetPath = Path.of(args.length > 0 ? args[0] : "evaluation/data/semantic_cache_50_pairs.json");
        Path reportPath = Path.of(args.length > 1 ? args[1] : "evaluation/reports/semantic-cache-evaluation-report.md");

        GatewayProperties props = new GatewayProperties();
        LocalHashingEmbeddingProvider embeddingProvider = new LocalHashingEmbeddingProvider(props);
        SemanticCacheEvaluationRunner runner = new SemanticCacheEvaluationRunner(
                embeddingProvider,
                new CacheIsolationKeyBuilder(),
                new ObjectMapper()
        );

        List<SemanticCachePair> pairs = runner.loadPairs(datasetPath);
        List<SemanticCacheThresholdResult> results = runner.evaluate(
                pairs, SemanticCacheEvaluationRunner.DEFAULT_THRESHOLDS
        );
        String markdown = runner.formatMarkdownReport(results);

        Files.createDirectories(reportPath.getParent());
        Files.writeString(reportPath, markdown);
        System.out.println(markdown);
        System.out.println("Saved report to: " + reportPath.toAbsolutePath());
    }
}
