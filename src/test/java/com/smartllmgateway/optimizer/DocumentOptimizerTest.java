package com.smartllmgateway.optimizer;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentOptimizerTest {

    private final DocumentOptimizer optimizer = new DocumentOptimizer();

    @Test
    void shouldSelectRelevantDocumentSectionsAndDropIrrelevantNoiseWithoutBreakingCodeBlocks() {
        String mixedDoc = """
                # Office Cafeteria
                Lunch menu includes pasta, soup, and salad every Wednesday.

                # Redis Rate Limiter Guide
                The gateway uses Bucket4j with Lettuce to enforce distributed token buckets in Redis.

                ```java
                Bandwidth limit = Bandwidth.builder()
                    .capacity(20)
                    .refillGreedy(20, Duration.ofMinutes(1))
                    .build();
                ```

                # Parking Rules
                All bicycles must be parked near Gate C before 9 AM.
                """;

        var out = optimizer.optimize(
                List.of(mixedDoc),
                "How does Bucket4j enforce rate limiting in Redis?",
                2,
                0.05
        );

        assertThat(out.originalSectionCount()).isEqualTo(3);
        assertThat(out.selectedSectionCount()).isLessThan(out.originalSectionCount());
        assertThat(String.join("\n", out.selectedSections()))
                .contains("Bucket4j")
                .contains("Redis")
                .contains("Bandwidth.builder()");
        assertThat(String.join("\n", out.selectedSections()))
                .doesNotContain("Office Cafeteria")
                .doesNotContain("Parking Rules");
    }
}
