package com.smartllmgateway.optimizer;

import com.smartllmgateway.dto.ChatMessage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ChatHistoryOptimizerTest {

    private final ChatHistoryOptimizer optimizer = new ChatHistoryOptimizer();

    @Test
    void shouldPreserveSystemInstructionsImportantMessagesAndRecentTurns() {
        List<ChatMessage> history = List.of(
                new ChatMessage("system", "Always answer in Java 21."),
                new ChatMessage("user", "Turn 1 hello"),
                new ChatMessage("assistant", "Turn 1 reply"),
                new ChatMessage("user", "[IMPORTANT] Never omit thread safety explanation."),
                new ChatMessage("assistant", "Turn 2 reply"),
                new ChatMessage("user", "Recent question"),
                new ChatMessage("assistant", "Recent answer")
        );

        var out = optimizer.optimize(history, 2);

        // Must preserve original system instruction
        assertThat(out.optimizedHistory()).anyMatch(m ->
                "system".equals(m.role()) && m.content().equals("Always answer in Java 21."));
        // Must preserve important tagged message
        assertThat(out.optimizedHistory()).anyMatch(m ->
                m.content().contains("[IMPORTANT] Never omit thread safety explanation."));
        // Must preserve 2 most recent non-system messages
        assertThat(out.optimizedHistory()).anyMatch(m -> m.content().equals("Recent question"));
        assertThat(out.optimizedHistory()).anyMatch(m -> m.content().equals("Recent answer"));
        // Older turns are compressed into a summary instead of keeping all turns verbatim
        assertThat(out.optimizedCount()).isLessThan(out.originalCount());
    }
}
