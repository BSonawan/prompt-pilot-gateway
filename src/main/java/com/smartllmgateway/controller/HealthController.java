package com.smartllmgateway.controller;

import com.smartllmgateway.circuitbreaker.LlmCircuitBreakerService;
import com.smartllmgateway.dto.HealthStatusDto;
import com.smartllmgateway.provider.LLMProviderRouter;
import com.smartllmgateway.repository.PgVectorSemanticCacheStore;
import com.smartllmgateway.statistics.StatisticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Exposes gateway dependency health across PostgreSQL, pgvector, Redis, Circuit Breaker, and LLM providers.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Health", description = "Gateway health and dependency availability")
public class HealthController {

    private final DataSource dataSource;
    private final PgVectorSemanticCacheStore pgVectorStore;
    private final StatisticsService statisticsService;
    private final LlmCircuitBreakerService circuitBreakerService;
    private final LLMProviderRouter providerRouter;

    public HealthController(
            DataSource dataSource,
            PgVectorSemanticCacheStore pgVectorStore,
            StatisticsService statisticsService,
            LlmCircuitBreakerService circuitBreakerService,
            LLMProviderRouter providerRouter) {
        this.dataSource = dataSource;
        this.pgVectorStore = pgVectorStore;
        this.statisticsService = statisticsService;
        this.circuitBreakerService = circuitBreakerService;
        this.providerRouter = providerRouter;
    }

    @GetMapping("/health")
    @Operation(summary = "Check gateway health, PostgreSQL, pgvector, Redis, and provider availability")
    public HealthStatusDto health() {
        boolean dbUp = isDatabaseReachable();
        boolean pgvector = pgVectorStore.isPgvectorEnabled();
        boolean redisUp = statisticsService.isRedisHealthy();
        String status = dbUp ? (redisUp ? "UP" : "DEGRADED_REDIS_FALLBACK") : "DOWN";

        Map<String, String> details = new LinkedHashMap<>();
        details.put("database", dbUp ? "REACHABLE" : "UNREACHABLE");
        details.put("pgvector", pgvector ? "ENABLED" : "JAVA_COSINE_FALLBACK");
        details.put("redis", redisUp ? "CONNECTED" : "IN_MEMORY_FALLBACK_ACTIVE");
        details.put("primaryProviderAvailable", String.valueOf(providerRouter.getPrimaryProvider().isAvailable()));
        details.put("backupProviderAvailable", String.valueOf(providerRouter.getBackupProvider().isAvailable()));

        return new HealthStatusDto(
                status,
                Instant.now(),
                dbUp,
                pgvector,
                redisUp,
                circuitBreakerService.getState().name(),
                providerRouter.getPrimaryProvider().getProviderName(),
                providerRouter.getBackupProvider().getProviderName(),
                details
        );
    }

    private boolean isDatabaseReachable() {
        try (Connection conn = dataSource.getConnection()) {
            return conn.isValid(2);
        } catch (Exception ex) {
            return false;
        }
    }
}
