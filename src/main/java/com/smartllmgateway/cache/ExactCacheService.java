package com.smartllmgateway.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartllmgateway.config.GatewayProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Exact-match cache backed by Redis.
 * Separates entries strictly by user/API key, model, system prompt, chat history, context, and prompt.
 * Degrades safely to a cache miss when Redis is unreachable, with a 5-second cooldown before retrying.
 */
@Service
public class ExactCacheService {

    private static final Logger log = LoggerFactory.getLogger(ExactCacheService.class);
    private static final long REDIS_RETRY_COOLDOWN_MS = 5_000L;

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final GatewayProperties properties;

    private final AtomicBoolean redisAvailable = new AtomicBoolean(true);
    private final AtomicLong nextRedisRetryEpochMs = new AtomicLong(0L);
    private final AtomicReference<String> lastRedisError = new AtomicReference<>(null);

    public ExactCacheService(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            GatewayProperties properties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public Optional<CachedPayload> get(String exactCacheKey) {
        if (!properties.getCache().isExactCacheEnabled() || !shouldTryRedis()) {
            return Optional.empty();
        }
        try {
            String raw = redisTemplate.opsForValue().get(exactCacheKey);
            redisAvailable.set(true);
            lastRedisError.set(null);
            if (raw == null || raw.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(raw, CachedPayload.class));
        } catch (JsonProcessingException ex) {
            log.warn("Corrupted exact cache entry for key {}: {}", exactCacheKey, ex.getMessage());
            return Optional.empty();
        } catch (Exception ex) {
            markRedisDown(ex);
            log.warn("Redis exact cache lookup failed ({}). Treating as cache miss.", ex.getMessage());
            return Optional.empty();
        }
    }

    public void put(String exactCacheKey, String answer, String modelUsed) {
        if (!properties.getCache().isExactCacheEnabled() || !shouldTryRedis()) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(new CachedPayload(answer, modelUsed));
            Duration ttl = Duration.ofSeconds(Math.max(1L, properties.getCache().getExactCacheTtlSeconds()));
            redisTemplate.opsForValue().set(exactCacheKey, json, ttl);
            redisAvailable.set(true);
            lastRedisError.set(null);
        } catch (Exception ex) {
            markRedisDown(ex);
            log.warn("Redis exact cache write failed ({}). Continuing without exact caching.", ex.getMessage());
        }
    }

    private boolean shouldTryRedis() {
        return redisAvailable.get() || System.currentTimeMillis() >= nextRedisRetryEpochMs.get();
    }

    private void markRedisDown(Exception ex) {
        redisAvailable.set(false);
        nextRedisRetryEpochMs.set(System.currentTimeMillis() + REDIS_RETRY_COOLDOWN_MS);
        lastRedisError.set(ex.getClass().getSimpleName() + ": " + ex.getMessage());
    }

    public boolean isRedisAvailable() {
        return redisAvailable.get();
    }

    public String getLastRedisError() {
        return lastRedisError.get();
    }

    public record CachedPayload(String answer, String modelUsed) {
    }
}
