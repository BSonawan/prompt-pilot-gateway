package com.smartllmgateway.statistics;

import com.smartllmgateway.cache.ExactCacheService;
import com.smartllmgateway.cache.SemanticCacheService;
import com.smartllmgateway.circuitbreaker.LlmCircuitBreakerService;
import com.smartllmgateway.config.GatewayProperties;
import com.smartllmgateway.dto.CacheStatsDto;
import com.smartllmgateway.dto.CircuitBreakerStatusDto;
import com.smartllmgateway.dto.GatewayStatsDto;
import com.smartllmgateway.dto.RedisStatsDto;
import com.smartllmgateway.dto.TokenStatsDto;
import com.smartllmgateway.entity.RequestAuditLog;
import com.smartllmgateway.limiter.RateLimiterService;
import com.smartllmgateway.repository.RequestAuditLogRepository;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Tracks real-time counters in Redis (with graceful fallback when Redis is unavailable)
 * and persists historical request analytics in PostgreSQL.
 */
@Service
public class StatisticsService {

    private static final Logger log = LoggerFactory.getLogger(StatisticsService.class);
    private static final String REDIS_STATS_HASH = "gateway:stats:realtime";
    private static final long REDIS_RETRY_COOLDOWN_MS = 5_000L;

    private final RequestAuditLogRepository auditRepository;
    private final StringRedisTemplate redisTemplate;
    private final RateLimiterService rateLimiterService;
    private final ExactCacheService exactCacheService;
    private final SemanticCacheService semanticCacheService;
    private final LlmCircuitBreakerService circuitBreakerService;
    private final GatewayProperties properties;

    private final AtomicBoolean redisCounterAvailable = new AtomicBoolean(true);
    private final java.util.concurrent.atomic.AtomicLong nextRedisRetryEpochMs = new java.util.concurrent.atomic.AtomicLong(0L);
    private final AtomicReference<String> lastCounterRedisError = new AtomicReference<>(null);

    public StatisticsService(
            RequestAuditLogRepository auditRepository,
            StringRedisTemplate redisTemplate,
            RateLimiterService rateLimiterService,
            ExactCacheService exactCacheService,
            SemanticCacheService semanticCacheService,
            LlmCircuitBreakerService circuitBreakerService,
            GatewayProperties properties) {
        this.auditRepository = auditRepository;
        this.redisTemplate = redisTemplate;
        this.rateLimiterService = rateLimiterService;
        this.exactCacheService = exactCacheService;
        this.semanticCacheService = semanticCacheService;
        this.circuitBreakerService = circuitBreakerService;
        this.properties = properties;
    }

    public void recordRequest(RequestAuditLog auditLog) {
        auditRepository.save(auditLog);
        incrementRedisCountersQuietly(auditLog);
    }

    private void incrementRedisCountersQuietly(RequestAuditLog entry) {
        if (!redisCounterAvailable.get() && System.currentTimeMillis() < nextRedisRetryEpochMs.get()) {
            return;
        }
        try {
            redisTemplate.opsForHash().increment(REDIS_STATS_HASH, "total_requests", 1L);
            redisTemplate.opsForHash().increment(REDIS_STATS_HASH, "status:" + entry.getStatus(), 1L);
            if (entry.isCacheHit()) {
                redisTemplate.opsForHash().increment(REDIS_STATS_HASH, "cache_hit:" + entry.getCacheType(), 1L);
                if (entry.getOriginalInputTokens() > 0) {
                    redisTemplate.opsForHash().increment(REDIS_STATS_HASH, "cache_input_tokens_saved", entry.getOriginalInputTokens());
                }
                if (entry.getOutputTokens() > 0) {
                    redisTemplate.opsForHash().increment(REDIS_STATS_HASH, "cache_output_tokens_saved", entry.getOutputTokens());
                }
            } else if ("SUCCESS".equals(entry.getStatus())) {
                redisTemplate.opsForHash().increment(REDIS_STATS_HASH, "cache_miss", 1L);
            }
            if (entry.getTokensSaved() != 0) {
                redisTemplate.opsForHash().increment(REDIS_STATS_HASH, "tokens_saved", entry.getTokensSaved());
                redisTemplate.opsForHash().increment(REDIS_STATS_HASH, "optimizer_tokens_saved", entry.getTokensSaved());
            }
            redisCounterAvailable.set(true);
            lastCounterRedisError.set(null);
        } catch (Exception ex) {
            redisCounterAvailable.set(false);
            nextRedisRetryEpochMs.set(System.currentTimeMillis() + REDIS_RETRY_COOLDOWN_MS);
            lastCounterRedisError.set(ex.getClass().getSimpleName() + ": " + ex.getMessage());
            log.debug("Redis real-time counter update skipped ({}). PostgreSQL audit log remains intact.", ex.getMessage());
        }
    }

    public GatewayStatsDto getGatewayStats() {
        long total = auditRepository.count();
        long successful = auditRepository.countByStatus("SUCCESS");
        long failed = auditRepository.countByStatus("FAILED");
        long rateLimited = auditRepository.countByStatus("RATE_LIMITED");
        long exactHits = auditRepository.countByCacheHitTrueAndCacheType("EXACT");
        long semanticHits = auditRepository.countByCacheHitTrueAndCacheType("SEMANTIC");
        long misses = auditRepository.countByCacheHitFalse();

        long totalCacheAttempts = exactHits + semanticHits + misses;
        double hitRate = totalCacheAttempts == 0
                ? 0.0
                : round2(((double) (exactHits + semanticHits) / totalCacheAttempts) * 100.0);

        long originalInput = auditRepository.sumOptimizerOriginalInputTokens();
        long optimizedInput = auditRepository.sumOptimizerOptimizedInputTokens();
        long actualInput = auditRepository.sumActualProviderInputTokens();
        long outputTokens = auditRepository.sumOutputTokens();
        long optimizerTokensSaved = auditRepository.sumOptimizerTokensSaved();
        long cacheInputTokensSaved = auditRepository.sumCacheInputTokensSaved();
        long cacheOutputTokensSaved = auditRepository.sumCacheOutputTokensSaved();
        long totalCacheTokensSaved = cacheInputTokensSaved + cacheOutputTokensSaved;
        long combinedTokensSaved = optimizerTokensSaved + totalCacheTokensSaved;
        double reductionPct = originalInput == 0
                ? 0.0
                : round2(((double) optimizerTokensSaved / originalInput) * 100.0);

        long primaryCount = auditRepository.countByBackupProviderUsedFalseAndStatus("SUCCESS");
        long backupCount = auditRepository.countByBackupProviderUsedTrue();
        double avgLatency = round2(auditRepository.averageResponseTimeMs());

        BigDecimal estCost = auditRepository.sumEstimatedCostUsd();
        BigDecimal actCost = auditRepository.sumActualCostUsd();

        return new GatewayStatsDto(
                total,
                successful,
                failed,
                rateLimited,
                exactHits,
                semanticHits,
                misses,
                hitRate,
                isRedisHealthy(),
                rateLimiterService.getFallbackUsageCount(),
                circuitBreakerService.getState().name(),
                primaryCount,
                backupCount,
                originalInput,
                optimizedInput,
                actualInput,
                outputTokens,
                optimizerTokensSaved,
                optimizerTokensSaved,
                cacheInputTokensSaved,
                cacheOutputTokensSaved,
                totalCacheTokensSaved,
                combinedTokensSaved,
                reductionPct,
                avgLatency,
                estCost,
                actCost
        );
    }

    public TokenStatsDto getTokenStats() {
        long originalInput = auditRepository.sumOptimizerOriginalInputTokens();
        long optimizedInput = auditRepository.sumOptimizerOptimizedInputTokens();
        long actualInput = auditRepository.sumActualProviderInputTokens();
        long outputTokens = auditRepository.sumOutputTokens();
        long optimizerTokensSaved = auditRepository.sumOptimizerTokensSaved();
        long cacheInputTokensSaved = auditRepository.sumCacheInputTokensSaved();
        long cacheOutputTokensSaved = auditRepository.sumCacheOutputTokensSaved();
        long totalCacheTokensSaved = cacheInputTokensSaved + cacheOutputTokensSaved;
        long combinedTokensSaved = optimizerTokensSaved + totalCacheTokensSaved;
        double reductionPct = originalInput == 0
                ? 0.0
                : round2(((double) optimizerTokensSaved / originalInput) * 100.0);

        return new TokenStatsDto(
                originalInput,
                optimizedInput,
                actualInput,
                outputTokens,
                optimizerTokensSaved,
                optimizerTokensSaved,
                cacheInputTokensSaved,
                cacheOutputTokensSaved,
                totalCacheTokensSaved,
                combinedTokensSaved,
                reductionPct,
                auditRepository.sumHistoryTokensSaved(),
                auditRepository.sumDocumentTokensSaved(),
                auditRepository.sumDuplicateTokensSaved(),
                auditRepository.sumEstimatedCostUsd(),
                auditRepository.sumActualCostUsd()
        );
    }

    public CacheStatsDto getCacheStats() {
        long exactHits = auditRepository.countByCacheHitTrueAndCacheType("EXACT");
        long semanticHits = auditRepository.countByCacheHitTrueAndCacheType("SEMANTIC");
        long misses = auditRepository.countByCacheHitFalse();
        long totalLookups = exactHits + semanticHits + misses;

        double exactRate = totalLookups == 0 ? 0.0 : round2(((double) exactHits / totalLookups) * 100.0);
        double semanticRate = totalLookups == 0 ? 0.0 : round2(((double) semanticHits / totalLookups) * 100.0);
        double overallRate = totalLookups == 0 ? 0.0 : round2(((double) (exactHits + semanticHits) / totalLookups) * 100.0);

        return new CacheStatsDto(
                exactHits,
                semanticHits,
                misses,
                totalLookups,
                exactRate,
                semanticRate,
                overallRate,
                semanticCacheService.getStoredEntryCount(),
                properties.getCache().getSemanticSimilarityThreshold(),
                properties.getCache().isExactCacheEnabled(),
                properties.getCache().isSemanticCacheEnabled()
        );
    }

    public RedisStatsDto getRedisStats() {
        boolean healthy = isRedisHealthy();
        String lastErr = firstNonNull(
                rateLimiterService.getLastRedisError(),
                exactCacheService.getLastRedisError(),
                lastCounterRedisError.get()
        );
        return new RedisStatsDto(
                healthy,
                rateLimiterService.getFallbackUsageCount(),
                rateLimiterService.isRedisAvailable() ? "REDIS_DISTRIBUTED" : "IN_MEMORY_CONCURRENT_HASH_MAP",
                exactCacheService.isRedisAvailable() ? "REDIS_PRIMARY" : "DEGRADED_BYPASS",
                redisCounterAvailable.get() ? "REDIS_REALTIME_COUNTERS" : "POSTGRES_ONLY_FALLBACK",
                lastErr
        );
    }

    public CircuitBreakerStatusDto getCircuitBreakerStatus() {
        CircuitBreaker.Metrics m = circuitBreakerService.getMetrics();
        CircuitBreakerConfig cfg = circuitBreakerService.getConfig();
        long primaryCount = auditRepository.countByBackupProviderUsedFalseAndStatus("SUCCESS");
        long backupCount = auditRepository.countByBackupProviderUsedTrue();

        return new CircuitBreakerStatusDto(
                LlmCircuitBreakerService.CIRCUIT_BREAKER_NAME,
                circuitBreakerService.getState().name(),
                m.getFailureRate(),
                m.getNumberOfBufferedCalls(),
                m.getNumberOfFailedCalls(),
                m.getNumberOfSuccessfulCalls(),
                m.getNumberOfNotPermittedCalls(),
                cfg.getFailureRateThreshold(),
                cfg.getSlidingWindowSize(),
                cfg.getMinimumNumberOfCalls(),
                cfg.getWaitIntervalFunctionInOpenState().apply(1) / 1000L,
                cfg.getPermittedNumberOfCallsInHalfOpenState(),
                primaryCount,
                backupCount
        );
    }

    public boolean isRedisHealthy() {
        return rateLimiterService.isRedisAvailable() && exactCacheService.isRedisAvailable();
    }

    private String firstNonNull(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return null;
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
