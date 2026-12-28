package com.smartllmgateway.evaluation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartllmgateway.cache.CacheIsolationKeyBuilder;
import com.smartllmgateway.cache.LocalHashingEmbeddingProvider;
import com.smartllmgateway.config.GatewayProperties;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SemanticCacheEvaluationRunnerTest {

    @Test
    void shouldEvaluate50PairsAcrossFiveSimilarityThresholds() throws Exception {
        GatewayProperties props = new GatewayProperties();
        SemanticCacheEvaluationRunner runner = new SemanticCacheEvaluationRunner(
                new LocalHashingEmbeddingProvider(props),
                new CacheIsolationKeyBuilder(),
                new ObjectMapper()
        );

        List<SemanticCachePair> pairs = runner.loadPairs(Path.of("evaluation/data/semantic_cache_50_pairs.json"));
        assertThat(pairs).hasSize(50);

        List<SemanticCacheThresholdResult> results = runner.evaluate(
                pairs, SemanticCacheEvaluationRunner.DEFAULT_THRESHOLDS
        );
        assertThat(results).hasSize(5);

        // Verify higher thresholds eliminate false cache hits compared to 0.70
        SemanticCacheThresholdResult t070 = results.get(0);
        SemanticCacheThresholdResult t095 = results.get(4);
        assertThat(t095.falsePositives()).isLessThanOrEqualTo(t070.falsePositives());
        assertThat(t095.precision()).isGreaterThanOrEqualTo(t070.precision());
    }
}
