package com.smartllmgateway.optimizer;

import com.smartllmgateway.dto.ChatMessage;
import com.smartllmgateway.exception.TokenBudgetExceededException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenBudgetTrimmerTest {

    private final TokenCountingService countingService = new TokenCountingService();
    private final DuplicateTextOptimizer duplicateTextOptimizer = new DuplicateTextOptimizer();
    private final DocumentOptimizer documentOptimizer = new DocumentOptimizer();
    private final TokenBudgetTrimmer trimmer = new TokenBudgetTrimmer(
            countingService, duplicateTextOptimizer, documentOptimizer
    );

    @Test
    void shouldTrimUnprotectedProseToFitBudgetWhileNeverCuttingProtectedContent() {
        String systemPrompt = "You are a strict Java 21 security mentor.";
        String codeBlock = """
                ```java
                Bandwidth limit = Bandwidth.builder()
                    .capacity(20)
                    .refillGreedy(20, Duration.ofMinutes(1))
                    .build();
                ```""";
        String question = "How does the token bucket snippet enforce rate limits?";

        List<ChatMessage> history = List.of(
                new ChatMessage("system", "Always cite Bucket4j APIs accurately."),
                new ChatMessage("user", "Earlier casual greeting about coffee and weather today."),
                new ChatMessage("assistant", "Hello! Happy to chat about anything before diving in."),
                new ChatMessage("user", "[IMPORTANT] Never omit capacity refill semantics."),
                new ChatMessage("system", "[Summary] U:Earlier greeting; A:Happy to chat")
        );
        List<String> docs = List.of(
                "Cafeteria serves pasta, soup, and sandwiches on Fridays with fresh lemonade for everyone.",
                "Rate limiter guide explaining distributed counters across clusters.\n\n" + codeBlock
        );
        String context = "[IMPORTANT] Tenant isolation is mandatory.\n\n"
                + "Additional background fluff explaining general server hardware specs, racks, cables, "
                + "cooling fans, office floor plans, and non-essential deployment trivia across data centers.";

        int beforeTokens = countingService.countPromptTokens(
                systemPrompt, history, docs, context, question, "gpt-4o-mini"
        );
        int maxInputTokens = 140;
        assertThat(beforeTokens).isGreaterThan(maxInputTokens);

        TokenBudgetTrimmer.BudgetTrimResult result = trimmer.trimToBudget(
                systemPrompt, history, 4, docs, context, question, "gpt-4o-mini", maxInputTokens
        );

        assertThat(result.trimmed()).isTrue();
        assertThat(result.finalTokens()).isLessThanOrEqualTo(maxInputTokens);
        assertThat(result.finalTokens()).isLessThan(beforeTokens);

        // Protected system history and [IMPORTANT] message must remain untouched
        assertThat(result.history()).anyMatch(m -> "Always cite Bucket4j APIs accurately.".equals(m.content()));
        assertThat(result.history()).anyMatch(m -> "[IMPORTANT] Never omit capacity refill semantics.".equals(m.content()));

        // Protected code block in documents and [IMPORTANT] paragraph in context must remain intact
        assertThat(String.join("\n", result.documents())).contains(codeBlock);
        assertThat(result.context()).contains("[IMPORTANT] Tenant isolation is mandatory.");
        // Lowest-relevance unprotected cafeteria document should have been dropped
        assertThat(String.join("\n", result.documents())).doesNotContain("Cafeteria");
    }

    @Test
    void shouldThrowClearErrorInsteadOfCuttingProtectedContentOrQuestionSilently() {
        String systemPrompt = "Strict system instructions that must never be dropped or shortened under any budget.";
        String bigCodeBlock = """
                ```java
                public class ProtectedKernel {
                    public void execute(String tenantKey, int capacity, int refillTokens, int periodSeconds) {
                        System.out.println("Executing protected token bucket verification step one");
                        System.out.println("Executing protected token bucket verification step two");
                        System.out.println("Executing protected token bucket verification step three");
                    }
                }
                ```""";
        List<ChatMessage> history = List.of(
                new ChatMessage("system", "Original system rule that must remain intact."),
                new ChatMessage("user", "[IMPORTANT] Keep all audit compliance guarantees verbatim.")
        );
        String question = "Explain every line of ProtectedKernel and list all compliance guarantees.";

        int protectedTokens = countingService.countPromptTokens(
                systemPrompt, history, List.of(bigCodeBlock), null, question, "gpt-4o-mini"
        );
        int impossibleBudget = 40;
        assertThat(protectedTokens).isGreaterThan(impossibleBudget);

        assertThatThrownBy(() -> trimmer.trimToBudget(
                systemPrompt, history, -1, List.of(bigCodeBlock), null, question, "gpt-4o-mini", impossibleBudget
        ))
                .isInstanceOf(TokenBudgetExceededException.class)
                .hasMessageContaining(String.valueOf(protectedTokens))
                .hasMessageContaining(String.valueOf(impossibleBudget))
                .hasMessageContaining("Protected content");
    }
}
