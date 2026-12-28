package com.smartllmgateway.limiter;

import com.smartllmgateway.config.GatewayProperties;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.ConsumptionProbe;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Token Bucket Rate Limiter using Bucket4j.
 *
 * <p>Primary path: Distributed token buckets stored in Redis via LettuceBasedProxyManager.
 * <p>Fallback path: Local in-memory ConcurrentHashMap of Bucket4j buckets whenever Redis
 * is unreachable. Tracks fallback usage and automatically attempts Redis reconnection after
 * a short cooldown window so distributed limiting resumes when Redis recovers.
 */
@Service
public class TokenBucketRateLimiterService implements RateLimiterService {

    private static final Logger log = LoggerFactory.getLogger(TokenBucketRateLimiterService.class);
    private static final long REDIS_RETRY_COOLDOWN_MS = 5_000L;

    private final GatewayProperties properties;
    private final RedisBucketBackend redisBucketBackend;
    private final ConcurrentHashMap<String, Bucket> inMemoryFallbackBuckets = new ConcurrentHashMap<>();

    private final AtomicBoolean redisAvailable = new AtomicBoolean(true);
    private final AtomicLong fallbackUsageCount = new AtomicLong(0L);
    private final AtomicLong nextRedisRetryEpochMs = new AtomicLong(0L);
    private final AtomicReference<String> lastRedisError = new AtomicReference<>(null);

    public TokenBucketRateLimiterService(GatewayProperties properties, RedisBucketBackend redisBucketBackend) {
        this.properties = properties;
        this.redisBucketBackend = redisBucketBackend;
    }

    @Override
    public RateLimitResult tryConsume(String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("API key must not be blank for rate limiting");
        }

        String normalizedKey = apiKey.trim();
        GatewayProperties.RateLimiterProperties config = properties.getRateLimiter();

        if (shouldTryRedis()) {
            try {
                String redisKey = config.getKeyPrefix() + normalizedKey;
                BucketConfiguration bucketConfig = RedisBucketBackend.createBucketConfiguration(
                        config.getCapacity(),
                        config.getRefillTokens(),
                        config.getRefillPeriodSeconds()
                );
                ConsumptionProbe probe = redisBucketBackend.tryConsume(redisKey, bucketConfig);
                redisAvailable.set(true);
                lastRedisError.set(null);
                return toResult(probe, false, true, config.getCapacity());
            } catch (Exception ex) {
                redisAvailable.set(false);
                lastRedisError.set(ex.getClass().getSimpleName() + ": " + ex.getMessage());
                nextRedisRetryEpochMs.set(System.currentTimeMillis() + REDIS_RETRY_COOLDOWN_MS);
                redisBucketBackend.resetConnection();
                log.warn("Redis rate limiter unavailable ({}). Falling back to in-memory ConcurrentHashMap bucket.",
                        ex.getMessage());
            }
        }

        // Fallback path: local thread-safe ConcurrentHashMap + Bucket4j local bucket
        fallbackUsageCount.incrementAndGet();
        Bucket localBucket = inMemoryFallbackBuckets.computeIfAbsent(normalizedKey, ignored -> createLocalBucket(config));
        ConsumptionProbe localProbe = localBucket.tryConsumeAndReturnRemaining(1);
        return toResult(localProbe, true, redisAvailable.get(), config.getCapacity());
    }

    private boolean shouldTryRedis() {
        if (redisAvailable.get()) {
            return true;
        }
        return System.currentTimeMillis() >= nextRedisRetryEpochMs.get();
    }

    private Bucket createLocalBucket(GatewayProperties.RateLimiterProperties config) {
        Bandwidth limit = Bandwidth.builder()
                .capacity(config.getCapacity())
                .refillGreedy(config.getRefillTokens(), Duration.ofSeconds(Math.max(1L, config.getRefillPeriodSeconds())))
                .build();
        return Bucket.builder()
                .addLimit(limit)
                .build();
    }

    private RateLimitResult toResult(ConsumptionProbe probe, boolean fallbackUsed, boolean redisOk, long capacity) {
        if (probe.isConsumed()) {
            return new RateLimitResult(true, probe.getRemainingTokens(), 0L, fallbackUsed, redisOk, capacity);
        }
        long waitSeconds = Math.max(1L, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()) + 1L);
        return new RateLimitResult(false, 0L, waitSeconds, fallbackUsed, redisOk, capacity);
    }

    @Override
    public boolean isRedisAvailable() {
        return redisAvailable.get();
    }

    @Override
    public long getFallbackUsageCount() {
        return fallbackUsageCount.get();
    }

    @Override
    public String getLastRedisError() {
        return lastRedisError.get();
    }

    /**
     * Exposed for testing and diagnostics to clear local fallback buckets.
     */
    public void clearLocalBuckets() {
        inMemoryFallbackBuckets.clear();
    }
}
