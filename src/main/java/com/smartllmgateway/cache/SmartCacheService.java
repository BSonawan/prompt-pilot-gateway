package com.smartllmgateway.cache;

import com.smartllmgateway.cache.CacheIsolationKeyBuilder.IsolationFingerprint;
import com.smartllmgateway.cache.ExactCacheService.CachedPayload;
import com.smartllmgateway.dto.ChatRequest;
import com.smartllmgateway.repository.PgVectorSemanticCacheStore.SemanticMatch;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Coordinates the two-tier Smart Cache lookup and write-back:
 * Tier 1: Exact Cache (Redis)
 * Tier 2: Semantic Cache (Embeddings + pgvector)
 */
@Service
public class SmartCacheService {

    private final CacheIsolationKeyBuilder keyBuilder;
    private final ExactCacheService exactCacheService;
    private final SemanticCacheService semanticCacheService;

    public SmartCacheService(
            CacheIsolationKeyBuilder keyBuilder,
            ExactCacheService exactCacheService,
            SemanticCacheService semanticCacheService) {
        this.keyBuilder = keyBuilder;
        this.exactCacheService = exactCacheService;
        this.semanticCacheService = semanticCacheService;
    }

    public CacheLookupResult lookup(String apiKey, String resolvedModel, ChatRequest request) {
        boolean cacheEnabled = request.cacheEnabled() == null || request.cacheEnabled();
        if (!cacheEnabled) {
            return CacheLookupResult.miss(exactCacheService.isRedisAvailable());
        }

        IsolationFingerprint fingerprint = keyBuilder.buildFingerprint(apiKey, resolvedModel, request);

        // Tier 1: Exact Cache in Redis
        Optional<CachedPayload> exact = exactCacheService.get(fingerprint.exactCacheKey());
        if (exact.isPresent()) {
            CachedPayload payload = exact.get();
            return CacheLookupResult.exactHit(
                    payload.answer(),
                    payload.modelUsed(),
                    exactCacheService.isRedisAvailable()
            );
        }

        // Tier 2: Semantic Cache in PostgreSQL / pgvector
        Optional<SemanticMatch> semantic = semanticCacheService.lookup(
                fingerprint,
                request.prompt(),
                request.semanticThreshold()
        );
        if (semantic.isPresent()) {
            SemanticMatch match = semantic.get();
            return CacheLookupResult.semanticHit(
                    match.responseText(),
                    resolvedModel,
                    match.similarity(),
                    exactCacheService.isRedisAvailable()
            );
        }

        return CacheLookupResult.miss(exactCacheService.isRedisAvailable());
    }

    public void store(String apiKey, String resolvedModel, ChatRequest request, String answer, String modelUsed) {
        boolean cacheEnabled = request.cacheEnabled() == null || request.cacheEnabled();
        if (!cacheEnabled || answer == null || answer.isBlank()) {
            return;
        }
        IsolationFingerprint fingerprint = keyBuilder.buildFingerprint(apiKey, resolvedModel, request);
        exactCacheService.put(fingerprint.exactCacheKey(), answer, modelUsed);
        semanticCacheService.store(fingerprint, request.prompt(), answer);
    }

    public boolean isRedisAvailable() {
        return exactCacheService.isRedisAvailable();
    }
}
