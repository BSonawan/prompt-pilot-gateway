package com.smartllmgateway.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartllmgateway.config.GatewayProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExactCacheServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOps;

    private GatewayProperties properties;
    private ExactCacheService exactCacheService;

    @BeforeEach
    void setUp() {
        properties = new GatewayProperties();
        properties.getCache().setExactCacheEnabled(true);
        properties.getCache().setExactCacheTtlSeconds(3600);
        exactCacheService = new ExactCacheService(redisTemplate, new ObjectMapper(), properties);
    }

    @Test
    void shouldStoreAndRetrieveExactCacheEntryFromRedis() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("cache:key:1"))
                .thenReturn("{\"answer\":\"Token bucket controls burst traffic.\",\"modelUsed\":\"gpt-4o-mini\"}");

        exactCacheService.put("cache:key:1", "Token bucket controls burst traffic.", "gpt-4o-mini");
        verify(valueOps).set(eq("cache:key:1"), any(String.class), eq(Duration.ofSeconds(3600)));

        Optional<ExactCacheService.CachedPayload> result = exactCacheService.get("cache:key:1");
        assertThat(result).isPresent();
        assertThat(result.get().answer()).isEqualTo("Token bucket controls burst traffic.");
        assertThat(result.get().modelUsed()).isEqualTo("gpt-4o-mini");
        assertThat(exactCacheService.isRedisAvailable()).isTrue();
    }

    @Test
    void shouldDegradeGracefullyWhenRedisIsDown() {
        when(redisTemplate.opsForValue()).thenThrow(new RedisConnectionFailureException("Redis down"));

        Optional<ExactCacheService.CachedPayload> result = exactCacheService.get("cache:key:1");
        assertThat(result).isEmpty();
        assertThat(exactCacheService.isRedisAvailable()).isFalse();
        assertThat(exactCacheService.getLastRedisError()).contains("RedisConnectionFailureException");
    }

    @Test
    void shouldReturnEmptyWhenExactCacheDisabled() {
        properties.getCache().setExactCacheEnabled(false);

        Optional<ExactCacheService.CachedPayload> result = exactCacheService.get("cache:key:1");
        assertThat(result).isEmpty();
    }
}
