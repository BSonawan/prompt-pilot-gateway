package com.smartllmgateway.cache;

import com.smartllmgateway.config.GatewayProperties;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Deterministic, offline-capable embedding provider using feature hashing over
 * stemmed content unigrams, directional word bigrams, and character 4-grams
 * into an L2-normalized vector.
 *
 * <p>Why this exists:
 * 1. Works with zero external API keys for local development, CI tests, and offline evaluation.
 * 2. Strips generic question-framing filler ("what is", "explain", "how do i") so genuine paraphrases
 *    cluster together, while keeping ordered bigrams and directional words ("to", "from", "enable",
 *    "disable", "ascending", "descending") so threshold trade-offs on look-alike queries can be measured honestly.
 */
@Component("localEmbeddingProvider")
public class LocalHashingEmbeddingProvider implements EmbeddingProvider {

    private static final Set<String> QUESTION_FILLER = Set.of(
            "the", "a", "an", "is", "are", "was", "were", "be", "been", "of",
            "and", "or", "in", "on", "for", "with", "that", "this", "it", "as", "by",
            "what", "how", "why", "when", "where", "which", "who", "do", "does", "did",
            "can", "could", "would", "should", "will", "please", "tell", "me", "i",
            "we", "you", "explain", "describe", "show", "list", "give", "used", "use",
            "work", "works", "working", "way", "ways", "benefit", "benefits", "purpose",
            "framework", "introduced", "properties", "mechanisms", "like", "about", "there"
    );

    private static final Set<String> DIRECTIONAL_TOKENS = Set.of(
            "to", "from", "into", "over", "vs", "versus", "enable", "disable",
            "start", "stop", "create", "drop", "ascending", "descending",
            "encode", "decode", "encrypt", "decrypt", "serialize", "deserialize",
            "push", "pull", "upgrade", "downgrade", "get", "post", "remove"
    );

    private final int dimensions;

    public LocalHashingEmbeddingProvider(GatewayProperties properties) {
        this.dimensions = Math.max(64, properties.getCache().getEmbeddingDimensions());
    }

    @Override
    public float[] embed(String text) {
        float[] vector = new float[dimensions];
        if (text == null || text.isBlank()) {
            return vector;
        }

        List<String> contentTokens = tokenizeAndStem(text);
        if (contentTokens.isEmpty()) {
            return vector;
        }

        // 1. Stemmed content unigrams (high weight 2.2)
        for (String token : contentTokens) {
            double weight = DIRECTIONAL_TOKENS.contains(token) ? 2.4 : 2.2;
            addFeature(vector, "u:" + token, weight);
        }

        // 2. Ordered content bigrams (weight 1.15) capture directionality ("java->to", "to->python")
        for (int i = 0; i < contentTokens.size() - 1; i++) {
            addFeature(vector, "b:" + contentTokens.get(i) + "->" + contentTokens.get(i + 1), 1.15);
        }

        // 3. Character 4-grams over content tokens (weight 0.40) capture root similarity
        String joined = String.join(" ", contentTokens);
        if (joined.length() >= 4) {
            for (int i = 0; i <= joined.length() - 4; i++) {
                addFeature(vector, "c:" + joined.substring(i, i + 4), 0.40);
            }
        }

        return VectorMath.normalize(vector);
    }

    private List<String> tokenizeAndStem(String text) {
        String cleaned = text.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9+.#\\s]", " ")
                .trim();
        if (cleaned.isEmpty()) {
            return List.of();
        }
        String[] parts = cleaned.split("\\s+");
        List<String> tokens = new ArrayList<>(parts.length);
        for (String raw : parts) {
            if (raw.isBlank() || QUESTION_FILLER.contains(raw)) {
                continue;
            }
            String stemmed = lightStem(raw);
            if (!stemmed.isBlank() && !QUESTION_FILLER.contains(stemmed)) {
                tokens.add(stemmed);
            }
        }
        // Fallback if everything was filtered
        if (tokens.isEmpty()) {
            for (String raw : parts) {
                if (!raw.isBlank()) {
                    tokens.add(raw);
                }
            }
        }
        return tokens;
    }

    private String lightStem(String word) {
        if (DIRECTIONAL_TOKENS.contains(word) || word.length() <= 4) {
            return word;
        }
        if (word.endsWith("encies")) return word.substring(0, word.length() - 6) + "ent";
        if (word.endsWith("ences")) return word.substring(0, word.length() - 5) + "e";
        if (word.endsWith("ence")) return word.substring(0, word.length() - 4);
        if (word.endsWith("ation")) return word.substring(0, word.length() - 5);
        if (word.endsWith("tion")) return word.substring(0, word.length() - 4);
        if (word.endsWith("ment")) return word.substring(0, word.length() - 4);
        if (word.endsWith("ness")) return word.substring(0, word.length() - 4);
        if (word.endsWith("ing") && word.length() > 5) return word.substring(0, word.length() - 3);
        if (word.endsWith("ies") && word.length() > 4) return word.substring(0, word.length() - 3) + "y";
        if (word.endsWith("es") && word.length() > 4) return word.substring(0, word.length() - 2);
        if (word.endsWith("ed") && word.length() > 4) return word.substring(0, word.length() - 2);
        if (word.endsWith("ly") && word.length() > 4) return word.substring(0, word.length() - 2);
        if (word.endsWith("s") && !word.endsWith("ss") && word.length() > 4) {
            return word.substring(0, word.length() - 1);
        }
        return word;
    }

    private void addFeature(float[] vector, String feature, double weight) {
        int hash = stableHash(feature);
        int index = Math.floorMod(hash, dimensions);
        int sign = ((hash >>> 31) == 0) ? 1 : -1;
        vector[index] += (float) (sign * weight);
    }

    private int stableHash(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return ((digest[0] & 0xFF) << 24)
                    | ((digest[1] & 0xFF) << 16)
                    | ((digest[2] & 0xFF) << 8)
                    | (digest[3] & 0xFF);
        } catch (NoSuchAlgorithmException ex) {
            return input.hashCode();
        }
    }

    @Override
    public int getDimensions() {
        return dimensions;
    }

    @Override
    public String getProviderName() {
        return "local-hashing-" + dimensions + "d";
    }
}
