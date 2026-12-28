package com.smartllmgateway.optimizer;

import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingRegistry;
import com.knuddels.jtokkit.api.EncodingType;
import com.smartllmgateway.dto.ChatMessage;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

/**
 * Counts tokens using JTokkit BPE tokenizers compatible with modern LLM families.
 * Clearly distinguishes pre-call estimated token counts from provider-reported token usage.
 */
@Service
public class TokenCountingService {

    private static final int TOKENS_PER_MESSAGE_FRAMING = 3;

    private final EncodingRegistry registry = Encodings.newDefaultEncodingRegistry();
    private final Encoding cl100k = registry.getEncoding(EncodingType.CL100K_BASE);
    private final Encoding o200k = registry.getEncoding(EncodingType.O200K_BASE);

    public TokenizerSelection selectTokenizer(String model) {
        String normalized = model == null ? "" : model.trim().toLowerCase(Locale.ROOT);
        if (normalized.startsWith("gpt-4o") || normalized.startsWith("o1") || normalized.startsWith("o3")) {
            return new TokenizerSelection("JTOK_O200K_BASE", o200k);
        }
        return new TokenizerSelection("JTOK_CL100K_BASE", cl100k);
    }

    public int countTextTokens(String text, String model) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        return selectTokenizer(model).encoding().countTokens(text);
    }

    public int countPromptTokens(
            String systemPrompt,
            List<ChatMessage> history,
            List<String> documents,
            String context,
            String userPrompt,
            String model) {

        Encoding encoding = selectTokenizer(model).encoding();
        int total = 0;

        if (systemPrompt != null && !systemPrompt.isBlank()) {
            total += encoding.countTokens(systemPrompt) + TOKENS_PER_MESSAGE_FRAMING;
        }

        if (history != null) {
            for (ChatMessage msg : history) {
                if (msg != null && msg.content() != null && !msg.content().isBlank()) {
                    total += encoding.countTokens(msg.content()) + TOKENS_PER_MESSAGE_FRAMING;
                }
            }
        }

        if (documents != null) {
            for (String doc : documents) {
                if (doc != null && !doc.isBlank()) {
                    total += encoding.countTokens(doc) + 2;
                }
            }
        }

        if (context != null && !context.isBlank()) {
            total += encoding.countTokens(context) + 2;
        }

        if (userPrompt != null && !userPrompt.isBlank()) {
            total += encoding.countTokens(userPrompt) + TOKENS_PER_MESSAGE_FRAMING;
        }

        return total;
    }

    public double calculateReductionPercentage(int originalTokens, int optimizedTokens) {
        if (originalTokens <= 0) {
            return 0.0;
        }
        double pct = ((double) (originalTokens - optimizedTokens) / originalTokens) * 100.0;
        return Math.round(pct * 100.0) / 100.0;
    }

    public record TokenizerSelection(String name, Encoding encoding) {
    }
}
