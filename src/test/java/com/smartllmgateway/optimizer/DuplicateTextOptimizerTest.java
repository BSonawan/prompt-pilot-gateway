package com.smartllmgateway.optimizer;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DuplicateTextOptimizerTest {

    private final DuplicateTextOptimizer optimizer = new DuplicateTextOptimizer();

    @Test
    void shouldRemoveDuplicateProseParagraphsWhilePreservingCodeBlocksIntact() {
        String codeBlock = """
                ```java
                public class RateLimiterDemo {
                    public void check() {
                        System.out.println("ok");
                        System.out.println("ok");
                    }
                }
                ```""";

        String input = """
                The Smart LLM Gateway checks rate limits first before accessing cache layers.

                %s

                The Smart LLM Gateway checks rate limits first before accessing cache layers.

                The Smart LLM Gateway checks rate limits first before accessing cache layers.
                """.formatted(codeBlock);

        var result = optimizer.deduplicateText(input);

        assertThat(result.duplicatesRemoved()).isEqualTo(2);
        // Repeated prose occurs only once
        int firstIdx = result.cleanedText().indexOf("The Smart LLM Gateway checks rate limits");
        int lastIdx = result.cleanedText().lastIndexOf("The Smart LLM Gateway checks rate limits");
        assertThat(firstIdx).isNotNegative();
        assertThat(firstIdx).isEqualTo(lastIdx);

        // Code block (including duplicate lines inside Java code and indentation) MUST remain 100% intact
        assertThat(result.cleanedText()).contains(codeBlock);
    }
}
