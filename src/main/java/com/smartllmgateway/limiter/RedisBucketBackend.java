package com.smartllmgateway.limiter;

import com.smartllmgateway.config.GatewayProperties;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.distributed.ExpirationAfterWriteStrategy;
import io.github.bucket4j.redis.lettuce.Bucket4jLettuce;
import io.github.bucket4j.redis.lettuce.cas.LettuceBasedProxyManager;
import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.codec.ByteArrayCodec;
import io.lettuce.core.codec.RedisCodec;
import io.lettuce.core.codec.StringCodec;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Encapsulates the Bucket4j + Lettuce Redis connection so distributed rate limiting
 * can be mocked cleanly in unit tests and fail fast when Redis is offline.
 */
@Component
public class RedisBucketBackend {

    private static final Logger log = LoggerFactory.getLogger(RedisBucketBackend.class);

    private final ObjectProvider<RedisConnectionFactory> connectionFactoryProvider;
    private final GatewayProperties properties;

    private volatile StatefulRedisConnection<String, byte[]> redisConnection;
    private volatile LettuceBasedProxyManager<String> proxyManager;

    public RedisBucketBackend(
            ObjectProvider<RedisConnectionFactory> connectionFactoryProvider,
            GatewayProperties properties) {
        this.connectionFactoryProvider = connectionFactoryProvider;
        this.properties = properties;
    }

    /**
     * Attempts to consume 1 token from the distributed Redis Bucket4j bucket.
     * Throws an exception if Redis is unreachable so the caller can fall back to ConcurrentHashMap.
     */
    public ConsumptionProbe tryConsume(String bucketKey, BucketConfiguration configuration) {
        LettuceBasedProxyManager<String> manager = getOrInitProxyManager();
        return manager.builder()
                .build(bucketKey, () -> configuration)
                .tryConsumeAndReturnRemaining(1);
    }

    private synchronized LettuceBasedProxyManager<String> getOrInitProxyManager() {
        if (proxyManager != null && redisConnection != null && redisConnection.isOpen()) {
            return proxyManager;
        }
        closeQuietly();

        RedisConnectionFactory factory = connectionFactoryProvider.getIfAvailable();
        if (!(factory instanceof LettuceConnectionFactory lettuceFactory)) {
            throw new IllegalStateException("LettuceConnectionFactory is not available");
        }

        Object nativeClient = lettuceFactory.getNativeClient();
        if (!(nativeClient instanceof RedisClient redisClient)) {
            throw new IllegalStateException("Standalone Lettuce RedisClient is not initialized");
        }

        RedisCodec<String, byte[]> codec = RedisCodec.of(StringCodec.UTF8, ByteArrayCodec.INSTANCE);
        this.redisConnection = redisClient.connect(codec);

        Duration refillPeriod = Duration.ofSeconds(Math.max(1L, properties.getRateLimiter().getRefillPeriodSeconds()));
        this.proxyManager = Bucket4jLettuce.casBasedBuilder(this.redisConnection)
                .expirationAfterWrite(ExpirationAfterWriteStrategy.basedOnTimeForRefillingBucketUpToMax(refillPeriod))
                .build();
        return this.proxyManager;
    }

    /**
     * Resets the cached Lettuce connection after an error so subsequent recovery checks reopen cleanly.
     */
    public synchronized void resetConnection() {
        closeQuietly();
    }

    @PreDestroy
    public synchronized void closeQuietly() {
        proxyManager = null;
        if (redisConnection != null) {
            try {
                redisConnection.close();
            } catch (Exception ex) {
                log.debug("Ignoring error closing Bucket4j Redis connection: {}", ex.getMessage());
            } finally {
                redisConnection = null;
            }
        }
    }

    public static BucketConfiguration createBucketConfiguration(long capacity, long refillTokens, long refillPeriodSeconds) {
        Bandwidth bandwidth = Bandwidth.builder()
                .capacity(capacity)
                .refillGreedy(refillTokens, Duration.ofSeconds(Math.max(1L, refillPeriodSeconds)))
                .build();
        return BucketConfiguration.builder()
                .addLimit(bandwidth)
                .build();
    }
}
