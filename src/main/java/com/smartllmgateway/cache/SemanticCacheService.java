package com.smartllmgateway.cache;

import com.smartllmgateway.cache.CacheIsolationKeyBuilder.IsolationFingerprint;
import com.smartllmgateway.config.GatewayProperties;
import com.smartllmgateway.repository.PgVectorSemanticCacheStore;
import com.smartllmgateway.repository.PgVectorSemanticCacheStore.SemanticMatch;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Semantic similarity cache backed by vector embeddings and pgvector.
 * Enforces strict isolation across user/API key, model, system prompt, chat history, and context.
 */
@Service
public class SemanticCacheService {

    private final EmbeddingProvider embeddingProvider;
    private final PgVectorSemanticCacheStore vectorStore;
    private final GatewayProperties properties;

    public SemanticCacheService(
            @Qualifier("primaryEmbeddingProvider") EmbeddingProvider embeddingProvider,
            PgVectorSemanticCacheStore vectorStore,
            GatewayProperties properties) {
        this.embeddingProvider = embeddingProvider;
        this.vectorStore = vectorStore;
        this.properties = properties;
    }

    public Optional<SemanticMatch> lookup(
            IsolationFingerprint fingerprint,
            String question,
            Double thresholdOverride) {
        if (!properties.getCache().isSemanticCacheEnabled() || question == null || question.isBlank()) {
            return Optional.empty();
        }
        double threshold = thresholdOverride != null
                ? thresholdOverride
                : properties.getCache().getSemanticSimilarityThreshold();
        float[] queryEmbedding = embeddingProvider.embed(question);
        return vectorStore.findBestMatch(
                fingerprint,
                queryEmbedding,
                threshold,
                properties.getCache().getSemanticCacheTtlSeconds()
        );
    }

    public void store(IsolationFingerprint fingerprint, String question, String answer) {
        if (!properties.getCache().isSemanticCacheEnabled() || question == null || question.isBlank()) {
            return;
        }
        float[] embedding = embeddingProvider.embed(question);
        vectorStore.save(fingerprint, question, answer, embedding);
    }

    public long getStoredEntryCount() {
        return vectorStore.countEntries();
    }

    public boolean isPgvectorEnabled() {
        return vectorStore.isPgvectorEnabled();
    }

    public void clearAll() {
        vectorStore.clearAll();
    }
}
