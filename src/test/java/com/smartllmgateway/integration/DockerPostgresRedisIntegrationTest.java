package com.smartllmgateway.integration;

import com.smartllmgateway.dto.ChatRequest;
import com.smartllmgateway.dto.ChatResponse;
import com.smartllmgateway.exception.RateLimitExceededException;
import com.smartllmgateway.repository.PgVectorSemanticCacheStore;
import com.smartllmgateway.service.ChatGatewayService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Full end-to-end integration test running against real PostgreSQL (pgvector) and Redis
 * via Testcontainers. Automatically skipped when Docker daemon is not running.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class DockerPostgresRedisIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres")
    )
            .withDatabaseName("smart_llm_gateway")
            .withUsername("gateway_user")
            .withPassword("gateway_pass");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
        registry.add("gateway.rate-limiter.capacity", () -> 3);
        registry.add("gateway.rate-limiter.refill-tokens", () -> 3);
    }

    @Autowired
    private ChatGatewayService chatGatewayService;

    @Autowired
    private PgVectorSemanticCacheStore pgVectorStore;

    @Test
    void shouldUseRealRedisRateLimiterExactCacheAndPgVectorSemanticCache() {
        assertThat(pgVectorStore.isPgvectorEnabled()).isTrue();

        ChatRequest req1 = new ChatRequest(
                null, "gpt-4o-mini", "Java tutor", "What is dependency injection in Spring Boot?",
                null, null, null, true, 0.85, 200, 0.2, null
        );
        ChatResponse res1 = chatGatewayService.processChat(req1, "tc-user-1");
        assertThat(res1.cacheHit()).isFalse();
        assertThat(res1.redisAvailable()).isTrue();
        assertThat(res1.rateLimitFallbackUsed()).isFalse();

        // Exact cache hit from Redis
        ChatResponse res2 = chatGatewayService.processChat(req1, "tc-user-1");
        assertThat(res2.cacheHit()).isTrue();
        assertThat(res2.cacheType()).isEqualTo("EXACT");

        // Semantic cache hit from pgvector
        ChatRequest paraphrase = new ChatRequest(
                null, "gpt-4o-mini", "Java tutor", "Explain dependency injection in the Spring Boot framework",
                null, null, null, true, 0.70, 200, 0.2, null
        );
        ChatResponse res3 = chatGatewayService.processChat(paraphrase, "tc-user-1");
        assertThat(res3.cacheHit()).isTrue();
        assertThat(res3.cacheType()).isEqualTo("SEMANTIC");

        // 4th request exceeds Bucket4j Redis capacity (3)
        assertThatThrownBy(() -> chatGatewayService.processChat(req1, "tc-user-1"))
                .isInstanceOf(RateLimitExceededException.class);
    }
}
