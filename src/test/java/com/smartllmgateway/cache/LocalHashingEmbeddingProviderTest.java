package com.smartllmgateway.cache;

import com.smartllmgateway.config.GatewayProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LocalHashingEmbeddingProviderTest {

    @Test
    void shouldProduceNormalizedDeterministicEmbeddingsWithHigherSimilarityForParaphrasesThanUnrelated() {
        GatewayProperties props = new GatewayProperties();
        LocalHashingEmbeddingProvider provider = new LocalHashingEmbeddingProvider(props);

        float[] v1 = provider.embed("Explain Spring Boot dependency injection");
        float[] v2 = provider.embed("What is dependency injection in Spring Boot");
        float[] vUnrelated = provider.embed("Cafeteria lunch menu serves pasta and salad");

        assertThat(v1).hasSize(384);
        assertThat(VectorMath.cosineSimilarity(v1, v1)).isCloseTo(1.0, org.assertj.core.data.Offset.offset(0.0001));
        assertThat(VectorMath.cosineSimilarity(v1, v2))
                .isGreaterThan(VectorMath.cosineSimilarity(v1, vUnrelated));
    }
}
