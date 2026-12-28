package com.smartllmgateway.service;

import com.smartllmgateway.cache.CacheIsolationKeyBuilder;
import com.smartllmgateway.cache.CacheLookupResult;
import com.smartllmgateway.cache.SmartCacheService;
import com.smartllmgateway.circuitbreaker.LlmCircuitBreakerService;
import com.smartllmgateway.circuitbreaker.LlmCircuitBreakerService.CircuitCallResult;
import com.smartllmgateway.dto.ChatRequest;
import com.smartllmgateway.dto.ChatResponse;
import com.smartllmgateway.dto.OptimizationDetailsDto;
import com.smartllmgateway.dto.TokenUsageDto;
import com.smartllmgateway.entity.RequestAuditLog;
import com.smartllmgateway.exception.RateLimitExceededException;
import com.smartllmgateway.limiter.RateLimitResult;
import com.smartllmgateway.limiter.RateLimiterService;
import com.smartllmgateway.optimizer.OptimizationResult;
import com.smartllmgateway.optimizer.TokenCountingService;
import com.smartllmgateway.optimizer.TokenOptimizerService;
import com.smartllmgateway.provider.LLMProvider;
import com.smartllmgateway.provider.LLMProviderRouter;
import com.smartllmgateway.provider.LLMRequest;
import com.smartllmgateway.provider.LLMResponse;
import com.smartllmgateway.statistics.PricingCalculator;
import com.smartllmgateway.statistics.StatisticsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Core gateway orchestrator implementing the exact required execution pipeline:
 *
 * <pre>
 * Rate Limiter -> Cache (Exact + Semantic) -> Token Optimizer -> Circuit Breaker -> LLM Provider -> Response
 * </pre>
 */
@Service
public class ChatGatewayService {

    private static final Logger log = LoggerFactory.getLogger(ChatGatewayService.class);

    private final RateLimiterService rateLimiterService;
    private final SmartCacheService smartCacheService;
    private final TokenOptimizerService tokenOptimizerService;
    private final TokenCountingService tokenCountingService;
    private final LlmCircuitBreakerService circuitBreakerService;
    private final LLMProviderRouter providerRouter;
    private final PricingCalculator pricingCalculator;
    private final StatisticsService statisticsService;
    private final CacheIsolationKeyBuilder keyBuilder;

    public ChatGatewayService(
            RateLimiterService rateLimiterService,
            SmartCacheService smartCacheService,
            TokenOptimizerService tokenOptimizerService,
            TokenCountingService tokenCountingService,
            LlmCircuitBreakerService circuitBreakerService,
            LLMProviderRouter providerRouter,
            PricingCalculator pricingCalculator,
            StatisticsService statisticsService,
            CacheIsolationKeyBuilder keyBuilder) {
        this.rateLimiterService = rateLimiterService;
        this.smartCacheService = smartCacheService;
        this.tokenOptimizerService = tokenOptimizerService;
        this.tokenCountingService = tokenCountingService;
        this.circuitBreakerService = circuitBreakerService;
        this.providerRouter = providerRouter;
        this.pricingCalculator = pricingCalculator;
        this.statisticsService = statisticsService;
        this.keyBuilder = keyBuilder;
    }

    public ChatResponse processChat(ChatRequest request, String resolvedApiKey) {
        String requestId = UUID.randomUUID().toString();
        MDC.put("requestId", requestId);
        long startNanos = System.nanoTime();

        String apiKeyHash = keyBuilder.sha256(resolvedApiKey);
        String maskedApiKey = keyBuilder.maskApiKey(resolvedApiKey);
        String modelRequested = providerRouter.resolveEffectiveModel(request.model());

        try {
            // 1. RATE LIMITER
            RateLimitResult limitResult = rateLimiterService.tryConsume(resolvedApiKey);
            if (!limitResult.allowed()) {
                long elapsedMs = elapsedMillis(startNanos);
                recordFailureAudit(
                        requestId, apiKeyHash, modelRequested, "RATE_LIMITED",
                        "Rate limit exceeded for key " + maskedApiKey,
                        elapsedMs, limitResult.redisAvailable(), limitResult.fallbackUsed()
                );
                throw new RateLimitExceededException(
                        maskedApiKey,
                        limitResult.retryAfterSeconds(),
                        limitResult.capacity()
                );
            }

            // 2. SMART CACHE (Exact Redis Cache -> Semantic pgvector Cache)
            CacheLookupResult cacheLookup = smartCacheService.lookup(resolvedApiKey, modelRequested, request);
            if (cacheLookup.hit()) {
                long elapsedMs = elapsedMillis(startNanos);
                String tokenizerName = tokenCountingService.selectTokenizer(modelRequested).name();
                int originalInputTokens = tokenCountingService.countPromptTokens(
                        request.systemPrompt(), request.history(), request.documents(),
                        request.context(), request.prompt(), modelRequested
                );
                int cachedOutputTokens = tokenCountingService.countTextTokens(cacheLookup.cachedAnswer(), modelRequested);
                int tokensSavedByCache = originalInputTokens + cachedOutputTokens;

                TokenUsageDto tokenUsage = new TokenUsageDto(
                        tokenizerName,
                        originalInputTokens,
                        0,
                        null,
                        cachedOutputTokens,
                        false,
                        0,
                        0,
                        tokensSavedByCache,
                        0.0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        false,
                        null,
                        null,
                        pricingCalculator.isPricingConfigured(modelRequested)
                );

                OptimizationDetailsDto optDetails = new OptimizationDetailsDto(
                        false, false, false, false, false,
                        request.history() != null ? request.history().size() : 0,
                        request.history() != null ? request.history().size() : 0,
                        0, 0, 0, request.maxOutputTokens(),
                        List.of("Served from " + cacheLookup.cacheType() + " cache; LLM provider skipped.")
                );

                recordCacheHitAudit(
                        requestId, apiKeyHash, modelRequested, cacheLookup,
                        originalInputTokens, cachedOutputTokens, elapsedMs,
                        limitResult.redisAvailable() && cacheLookup.redisAvailable(),
                        limitResult.fallbackUsed()
                );

                return new ChatResponse(
                        requestId,
                        cacheLookup.cachedAnswer(),
                        modelRequested,
                        cacheLookup.modelUsed() != null ? cacheLookup.modelUsed() : modelRequested,
                        "CACHE_" + cacheLookup.cacheType(),
                        false,
                        circuitBreakerService.getState().name(),
                        true,
                        cacheLookup.cacheType(),
                        cacheLookup.similarityScore(),
                        limitResult.redisAvailable() && cacheLookup.redisAvailable(),
                        limitResult.fallbackUsed(),
                        limitResult.remainingTokens(),
                        elapsedMs,
                        tokenUsage,
                        optDetails
                );
            }

            // 3. TOKEN OPTIMIZER
            OptimizationResult opt = tokenOptimizerService.optimize(request, modelRequested);

            // 4. CIRCUIT BREAKER -> 5. LLM PROVIDER (Primary with Backup Failover)
            LLMRequest llmRequest = new LLMRequest(
                    requestId,
                    modelRequested,
                    opt.systemPrompt(),
                    opt.history(),
                    opt.documents(),
                    opt.context(),
                    opt.userPrompt(),
                    opt.maxOutputTokens(),
                    request.temperature()
            );

            LLMProvider primary = providerRouter.getPrimaryProvider();
            LLMProvider backup = providerRouter.getBackupProvider();
            CircuitCallResult callResult = circuitBreakerService.executeWithFallback(primary, backup, llmRequest);
            LLMResponse llmResponse = callResult.response();

            // Write back successful response into Exact + Semantic Caches
            smartCacheService.store(
                    resolvedApiKey,
                    modelRequested,
                    request,
                    llmResponse.content(),
                    llmResponse.modelUsed()
            );

            long elapsedMs = elapsedMillis(startNanos);

            // 6. TOKEN VERIFICATION, PRICING & RESPONSE
            boolean outputFromProvider = llmResponse.providerOutputTokens() != null;
            int outputTokens = outputFromProvider
                    ? llmResponse.providerOutputTokens()
                    : tokenCountingService.countTextTokens(llmResponse.content(), llmResponse.modelUsed());

            Integer actualProviderInput = llmResponse.providerInputTokens();
            int totalTokens = (llmResponse.providerTotalTokens() != null)
                    ? llmResponse.providerTotalTokens()
                    : ((actualProviderInput != null ? actualProviderInput : opt.optimizedInputTokens()) + outputTokens);

            boolean pricingConfigured = pricingCalculator.isPricingConfigured(llmResponse.modelUsed());
            BigDecimal estimatedCost = pricingCalculator.calculateCostUsd(
                    llmResponse.modelUsed(),
                    opt.optimizedInputTokens(),
                    outputTokens
            );
            BigDecimal actualCost = actualProviderInput != null
                    ? pricingCalculator.calculateCostUsd(llmResponse.modelUsed(), actualProviderInput, outputTokens)
                    : null;

            TokenUsageDto tokenUsage = new TokenUsageDto(
                    opt.tokenizerName(),
                    opt.originalInputTokens(),
                    opt.optimizedInputTokens(),
                    actualProviderInput,
                    outputTokens,
                    outputFromProvider,
                    totalTokens,
                    opt.tokensSaved(),
                    0,
                    opt.tokenReductionPercentage(),
                    opt.historyTokensSaved(),
                    opt.documentTokensSaved(),
                    opt.duplicateTokensSaved(),
                    opt.responseLengthTokensDelta(),
                    opt.budgetTokensSaved(),
                    opt.tokenIncreaseDetected(),
                    estimatedCost,
                    actualCost,
                    pricingConfigured
            );

            boolean redisHealthy = limitResult.redisAvailable() && smartCacheService.isRedisAvailable();
            recordSuccessAudit(
                    requestId, apiKeyHash, modelRequested, llmResponse, callResult,
                    opt, tokenUsage, elapsedMs, redisHealthy, limitResult.fallbackUsed()
            );

            log.info("Gateway request {} completed: model={}, provider={}, cacheHit=false, origTokens={}, optTokens={}, saved={} ({}%), latency={}ms",
                    requestId, llmResponse.modelUsed(), llmResponse.providerName(),
                    opt.originalInputTokens(), opt.optimizedInputTokens(),
                    opt.tokensSaved(), opt.tokenReductionPercentage(), elapsedMs);

            return new ChatResponse(
                    requestId,
                    llmResponse.content(),
                    modelRequested,
                    llmResponse.modelUsed(),
                    llmResponse.providerName(),
                    callResult.backupProviderUsed(),
                    callResult.circuitBreakerState(),
                    false,
                    "NONE",
                    null,
                    redisHealthy,
                    limitResult.fallbackUsed(),
                    limitResult.remainingTokens(),
                    elapsedMs,
                    tokenUsage,
                    opt.details()
            );
        } catch (RateLimitExceededException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            long elapsedMs = elapsedMillis(startNanos);
            recordFailureAudit(
                    requestId, apiKeyHash, modelRequested, "FAILED",
                    ex.getMessage(), elapsedMs,
                    rateLimiterService.isRedisAvailable(), false
            );
            throw ex;
        } finally {
            MDC.remove("requestId");
        }
    }

    private void recordSuccessAudit(
            String requestId,
            String apiKeyHash,
            String modelRequested,
            LLMResponse llmResponse,
            CircuitCallResult callResult,
            OptimizationResult opt,
            TokenUsageDto usage,
            long elapsedMs,
            boolean redisHealthy,
            boolean fallbackUsed) {
        RequestAuditLog logEntry = new RequestAuditLog();
        logEntry.setRequestId(requestId);
        logEntry.setApiKeyHash(apiKeyHash);
        logEntry.setModelRequested(modelRequested);
        logEntry.setModelUsed(llmResponse.modelUsed());
        logEntry.setProviderUsed(llmResponse.providerName());
        logEntry.setBackupProviderUsed(callResult.backupProviderUsed());
        logEntry.setCircuitBreakerState(callResult.circuitBreakerState());
        logEntry.setStatus("SUCCESS");
        logEntry.setCacheHit(false);
        logEntry.setCacheType("NONE");
        logEntry.setOriginalInputTokens(opt.originalInputTokens());
        logEntry.setOptimizedInputTokens(opt.optimizedInputTokens());
        logEntry.setActualProviderInputTokens(usage.actualProviderInputTokens());
        logEntry.setOutputTokens(usage.outputTokens());
        logEntry.setTokensSaved(opt.tokensSaved());
        logEntry.setTokenReductionPercentage(opt.tokenReductionPercentage());
        logEntry.setHistoryTokensSaved(opt.historyTokensSaved());
        logEntry.setDocumentTokensSaved(opt.documentTokensSaved());
        logEntry.setDuplicateTokensSaved(opt.duplicateTokensSaved());
        logEntry.setEstimatedCostUsd(usage.estimatedCostUsd());
        logEntry.setActualCostUsd(usage.actualCostUsd());
        logEntry.setResponseTimeMs(elapsedMs);
        logEntry.setRedisAvailable(redisHealthy);
        logEntry.setInMemoryFallbackUsed(fallbackUsed);
        logEntry.setCreatedAt(Instant.now());
        statisticsService.recordRequest(logEntry);
    }

    private void recordCacheHitAudit(
            String requestId,
            String apiKeyHash,
            String modelRequested,
            CacheLookupResult cacheLookup,
            int originalInputTokens,
            int cachedOutputTokens,
            long elapsedMs,
            boolean redisHealthy,
            boolean fallbackUsed) {
        RequestAuditLog logEntry = new RequestAuditLog();
        logEntry.setRequestId(requestId);
        logEntry.setApiKeyHash(apiKeyHash);
        logEntry.setModelRequested(modelRequested);
        logEntry.setModelUsed(cacheLookup.modelUsed() != null ? cacheLookup.modelUsed() : modelRequested);
        logEntry.setProviderUsed("CACHE_" + cacheLookup.cacheType());
        logEntry.setBackupProviderUsed(false);
        logEntry.setCircuitBreakerState(circuitBreakerService.getState().name());
        logEntry.setStatus("SUCCESS");
        logEntry.setCacheHit(true);
        logEntry.setCacheType(cacheLookup.cacheType());
        logEntry.setSemanticSimilarityScore(cacheLookup.similarityScore());
        logEntry.setOriginalInputTokens(originalInputTokens);
        logEntry.setOptimizedInputTokens(0);
        logEntry.setActualProviderInputTokens(null);
        logEntry.setOutputTokens(cachedOutputTokens);
        logEntry.setTokensSaved(0);
        logEntry.setTokenReductionPercentage(0.0);
        logEntry.setResponseTimeMs(elapsedMs);
        logEntry.setRedisAvailable(redisHealthy);
        logEntry.setInMemoryFallbackUsed(fallbackUsed);
        logEntry.setCreatedAt(Instant.now());
        statisticsService.recordRequest(logEntry);
    }

    private void recordFailureAudit(
            String requestId,
            String apiKeyHash,
            String modelRequested,
            String status,
            String errorMessage,
            long elapsedMs,
            boolean redisAvailable,
            boolean fallbackUsed) {
        RequestAuditLog logEntry = new RequestAuditLog();
        logEntry.setRequestId(requestId);
        logEntry.setApiKeyHash(apiKeyHash);
        logEntry.setModelRequested(modelRequested);
        logEntry.setStatus(status);
        logEntry.setCircuitBreakerState(circuitBreakerService.getState().name());
        logEntry.setCacheHit(false);
        logEntry.setCacheType("NONE");
        logEntry.setResponseTimeMs(elapsedMs);
        logEntry.setRedisAvailable(redisAvailable);
        logEntry.setInMemoryFallbackUsed(fallbackUsed);
        logEntry.setErrorMessage(errorMessage != null && errorMessage.length() > 500
                ? errorMessage.substring(0, 500)
                : errorMessage);
        logEntry.setCreatedAt(Instant.now());
        statisticsService.recordRequest(logEntry);
    }

    private long elapsedMillis(long startNanos) {
        return Math.max(1L, (System.nanoTime() - startNanos) / 1_000_000L);
    }
}
