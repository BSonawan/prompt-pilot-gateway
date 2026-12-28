package com.smartllmgateway.limiter;

import com.smartllmgateway.config.GatewayProperties;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.ConsumptionProbe;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TokenBucketRateLimiterServiceTest {

    @Mock
    private RedisBucketBackend redisBucketBackend;

    private GatewayProperties properties;
    private TokenBucketRateLimiterService rateLimiter;

    @BeforeEach
    void setUp() {
        properties = new GatewayProperties();
        properties.getRateLimiter().setCapacity(3);
        properties.getRateLimiter().setRefillTokens(3);
        properties.getRateLimiter().setRefillPeriodSeconds(60);
        properties.getRateLimiter().setKeyPrefix("test:rl:");
        rateLimiter = new TokenBucketRateLimiterService(properties, redisBucketBackend);
    }

    @Test
    void shouldUseDistributedRedisWhenAvailableAndEnforceRateLimit() {
        when(redisBucketBackend.tryConsume(eq("test:rl:user-1"), any(BucketConfiguration.class)))
                .thenReturn(ConsumptionProbe.consumed(2, 0))
                .thenReturn(ConsumptionProbe.consumed(1, 0))
                .thenReturn(ConsumptionProbe.consumed(0, 0))
                .thenReturn(ConsumptionProbe.rejected(0, 15_000_000_000L, 15_000_000_000L));

        RateLimitResult r1 = rateLimiter.tryConsume("user-1");
        RateLimitResult r2 = rateLimiter.tryConsume("user-1");
        RateLimitResult r3 = rateLimiter.tryConsume("user-1");
        RateLimitResult r4 = rateLimiter.tryConsume("user-1");

        assertThat(r1.allowed()).isTrue();
        assertThat(r1.fallbackUsed()).isFalse();
        assertThat(r1.redisAvailable()).isTrue();
        assertThat(r1.remainingTokens()).isEqualTo(2);

        assertThat(r2.allowed()).isTrue();
        assertThat(r3.allowed()).isTrue();

        assertThat(r4.allowed()).isFalse();
        assertThat(r4.capacity()).isEqualTo(3L);
        assertThat(r4.retryAfterSeconds()).isGreaterThanOrEqualTo(1L);
        assertThat(rateLimiter.getFallbackUsageCount()).isZero();
    }

    @Test
    void shouldFallbackToConcurrentHashMapWhenRedisFailsAndIsolateApiKeys() {
        when(redisBucketBackend.tryConsume(any(), any()))
                .thenThrow(new RedisConnectionFailureException("Connection refused: localhost:6379"));

        // API key A consumes all 3 tokens, 4th is rejected
        assertThat(rateLimiter.tryConsume("key-a").allowed()).isTrue();
        assertThat(rateLimiter.tryConsume("key-a").allowed()).isTrue();
        assertThat(rateLimiter.tryConsume("key-a").allowed()).isTrue();
        RateLimitResult fourthKeyA = rateLimiter.tryConsume("key-a");
        assertThat(fourthKeyA.allowed()).isFalse();
        assertThat(fourthKeyA.capacity()).isEqualTo(3L);
        assertThat(fourthKeyA.fallbackUsed()).isTrue();
        assertThat(fourthKeyA.redisAvailable()).isFalse();

        // API key B still has its own independent bucket of 3 tokens
        RateLimitResult firstKeyB = rateLimiter.tryConsume("key-b");
        assertThat(firstKeyB.allowed()).isTrue();
        assertThat(firstKeyB.remainingTokens()).isEqualTo(2);
        assertThat(firstKeyB.fallbackUsed()).isTrue();

        assertThat(rateLimiter.isRedisAvailable()).isFalse();
        assertThat(rateLimiter.getFallbackUsageCount()).isEqualTo(5L);
        assertThat(rateLimiter.getLastRedisError()).contains("RedisConnectionFailureException");
    }

    @Test
    void shouldRejectBlankApiKey() {
        assertThatThrownBy(() -> rateLimiter.tryConsume("   "))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
