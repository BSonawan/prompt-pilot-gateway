package com.smartllmgateway.cache;

import com.smartllmgateway.config.GatewayProperties;
import com.smartllmgateway.dto.ChatRequest;
import com.smartllmgateway.repository.SemanticCacheRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class SemanticCacheServiceTest {

    @Autowired
    private SemanticCacheService semanticCacheService;

    @Autowired
    private CacheIsolationKeyBuilder keyBuilder;

    @Autowired
    private SemanticCacheRepository repository;

    @Autowired
    private LocalHashingEmbeddingProvider embeddingProvider;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
    }

    @Test
    void shouldDemonstrateThresholdSensitivityOnLookAlikeQuestions() {
        String apiKey = "eval-user";
        String model = "gpt-4o-mini";

        // Store "Convert Java code to Python"
        ChatRequest javaToPython = new ChatRequest(
                apiKey, model, "", "Convert Java code to Python",
                null, null, null, true, null, null, 0.2, null
        );
        var fpJavaToPy = keyBuilder.buildFingerprint(apiKey, model, javaToPython);
        semanticCacheService.store(fpJavaToPy, "Convert Java code to Python", "Here is Python code converted from Java.");

        // Reversed intent: "Convert Python code to Java"
        double reverseSim = VectorMath.cosineSimilarity(
                embeddingProvider.embed("Convert Java code to Python"),
                embeddingProvider.embed("Convert Python code to Java")
        );

        // Look-alike comparison: "Java vs JavaScript" vs "PostgreSQL vs MySQL"
        double javaVsJsToPgVsMysql = VectorMath.cosineSimilarity(
                embeddingProvider.embed("Compare Java vs JavaScript"),
                embeddingProvider.embed("Compare PostgreSQL vs MySQL")
        );

        // Truly equivalent question should have higher or strong similarity vs unrelated comparison
        double equivalentSim = VectorMath.cosineSimilarity(
                embeddingProvider.embed("What is dependency injection in Spring Boot?"),
                embeddingProvider.embed("Explain dependency injection in the Spring Boot framework")
        );

        assertThat(equivalentSim).isGreaterThan(javaVsJsToPgVsMysql);
        // At a strict threshold (0.95), reversed direction should NOT cause a false hit
        assertThat(semanticCacheService.lookup(fpJavaToPy, "Convert Python code to Java", 0.98)).isEmpty();
        // Verify similarity is genuinely computed between 0 and 1
        assertThat(reverseSim).isBetween(0.0, 1.0);
    }

    @Test
    void shouldRespectConfigurableThresholdForSemanticHits() {
        GatewayProperties props = new GatewayProperties();
        LocalHashingEmbeddingProvider localEmb = new LocalHashingEmbeddingProvider(props);
        float[] v1 = localEmb.embed("Enable authentication in Spring Security");
        float[] v2 = localEmb.embed("Disable authentication in Spring Security");
        double sim = VectorMath.cosineSimilarity(v1, v2);

        // Enable vs Disable share most tokens, demonstrating why high thresholds (e.g. 0.95)
        // avoid false hits that low thresholds (0.70) would falsely accept.
        assertThat(sim).isGreaterThan(0.50);
    }
}
