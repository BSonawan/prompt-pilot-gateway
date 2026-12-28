package com.smartllmgateway.cache;

import com.smartllmgateway.dto.ChatMessage;
import com.smartllmgateway.dto.ChatRequest;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/**
 * Computes deterministic SHA-256 isolation fingerprints so neither the exact cache
 * nor the semantic cache ever leaks responses across different users, models,
 * system prompts, chat histories, or request contexts.
 */
@Component
public class CacheIsolationKeyBuilder {

    public IsolationFingerprint buildFingerprint(String apiKey, String resolvedModel, ChatRequest request) {
        String userKey = sha256(normalize(apiKey));
        String model = normalize(resolvedModel);
        String systemPromptHash = sha256(normalize(request.systemPrompt()));
        String chatHistoryHash = sha256(canonicalizeHistory(request.history()));
        String contextHash = sha256(canonicalizeContext(request.documents(), request.context()));
        Integer effectiveMaxOutputTokens =
                (request.optimizerConfig() != null && request.optimizerConfig().maxOutputTokens() != null)
                        ? request.optimizerConfig().maxOutputTokens()
                        : request.maxOutputTokens();
        String generationParamsHash = sha256(canonicalizeGenerationParams(effectiveMaxOutputTokens, request.temperature()));
        String exactCacheKey = "gateway:cache:exact:" + sha256(
                userKey + "|" + model + "|" + systemPromptHash + "|" + chatHistoryHash + "|"
                        + contextHash + "|" + generationParamsHash + "|" + normalize(request.prompt())
        );
        return new IsolationFingerprint(
                userKey,
                model,
                systemPromptHash,
                chatHistoryHash,
                contextHash,
                generationParamsHash,
                exactCacheKey
        );
    }

    public String maskApiKey(String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            return "anonymous";
        }
        String trimmed = apiKey.trim();
        if (trimmed.length() <= 6) {
            return "***" + trimmed.substring(Math.max(0, trimmed.length() - 2));
        }
        return trimmed.substring(0, 3) + "..." + trimmed.substring(trimmed.length() - 3);
    }

    public String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest((input == null ? "" : input).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private String canonicalizeHistory(List<ChatMessage> history) {
        if (history == null || history.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (ChatMessage msg : history) {
            sb.append(normalize(msg.role()).toLowerCase())
                    .append(':')
                    .append(normalize(msg.content()))
                    .append('\n');
        }
        return sb.toString();
    }

    private String canonicalizeContext(List<String> documents, String context) {
        StringBuilder sb = new StringBuilder();
        if (documents != null) {
            for (String doc : documents) {
                sb.append("DOC:").append(normalize(doc)).append('\n');
            }
        }
        if (context != null && !context.isBlank()) {
            sb.append("CTX:").append(normalize(context));
        }
        return sb.toString();
    }

    private String canonicalizeGenerationParams(Integer maxOutputTokens, Double temperature) {
        String tempStr = temperature == null ? "null" : Double.toString(temperature == 0.0 ? 0.0 : temperature);
        return "maxOutputTokens=" + maxOutputTokens + "|temperature=" + tempStr;
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    public record IsolationFingerprint(
            String userKey,
            String model,
            String systemPromptHash,
            String chatHistoryHash,
            String contextHash,
            String generationParamsHash,
            String exactCacheKey
    ) {
    }
}
