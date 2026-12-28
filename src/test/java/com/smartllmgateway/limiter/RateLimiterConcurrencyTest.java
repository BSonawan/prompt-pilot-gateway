package com.smartllmgateway.limiter;

import com.smartllmgateway.config.GatewayProperties;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.RedisConnectionFailureException;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class RateLimiterConcurrencyTest {

    @Test
    void shouldEnforceExactBucketCapacityUnderSimultaneousRequestsInFallbackMode() throws Exception {
        GatewayProperties properties = new GatewayProperties();
        properties.getRateLimiter().setCapacity(10);
        properties.getRateLimiter().setRefillTokens(10);
        properties.getRateLimiter().setRefillPeriodSeconds(60);

        RedisBucketBackend failingRedis = Mockito.mock(RedisBucketBackend.class);
        when(failingRedis.tryConsume(any(), any()))
                .thenThrow(new RedisConnectionFailureException("Simulated Redis outage"));

        TokenBucketRateLimiterService limiter = new TokenBucketRateLimiterService(properties, failingRedis);

        int threads = 25;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch readyLatch = new CountDownLatch(threads);
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger allowedCount = new AtomicInteger(0);
        AtomicInteger rejectedCount = new AtomicInteger(0);

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(executor.submit(() -> {
                readyLatch.countDown();
                try {
                    startLatch.await();
                    RateLimitResult res = limiter.tryConsume("concurrent-user-key");
                    if (res.allowed()) {
                        allowedCount.incrementAndGet();
                    } else {
                        rejectedCount.incrementAndGet();
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }));
        }

        readyLatch.await();
        startLatch.countDown();
        for (Future<?> f : futures) {
            f.get();
        }
        executor.shutdownNow();

        assertThat(allowedCount.get()).isEqualTo(10);
        assertThat(rejectedCount.get()).isEqualTo(15);
    }
}
