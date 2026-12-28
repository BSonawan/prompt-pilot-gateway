package com.smartllmgateway.statistics;

import com.smartllmgateway.entity.RequestAuditLog;
import com.smartllmgateway.repository.RequestAuditLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class StatisticsServiceTest {

    @Autowired
    private StatisticsService statisticsService;

    @Autowired
    private RequestAuditLogRepository auditRepository;

    @BeforeEach
    void setUp() {
        auditRepository.deleteAll();
    }

    @Test
    void shouldPersistAndAggregateGatewayTokenCacheAndCircuitBreakerStats() {
        RequestAuditLog missLog = new RequestAuditLog();
        missLog.setRequestId(UUID.randomUUID().toString());
        missLog.setApiKeyHash("hash-1");
        missLog.setModelRequested("gpt-4o-mini");
        missLog.setModelUsed("gpt-4o-mini");
        missLog.setProviderUsed("fake-primary");
        missLog.setBackupProviderUsed(false);
        missLog.setCircuitBreakerState("CLOSED");
        missLog.setStatus("SUCCESS");
        missLog.setCacheHit(false);
        missLog.setCacheType("NONE");
        missLog.setOriginalInputTokens(100);
        missLog.setOptimizedInputTokens(60);
        missLog.setActualProviderInputTokens(60);
        missLog.setOutputTokens(20);
        missLog.setTokensSaved(40);
        missLog.setTokenReductionPercentage(40.0);
        missLog.setHistoryTokensSaved(15);
        missLog.setDocumentTokensSaved(15);
        missLog.setDuplicateTokensSaved(10);
        missLog.setEstimatedCostUsd(new BigDecimal("0.00002100"));
        missLog.setActualCostUsd(new BigDecimal("0.00002100"));
        missLog.setResponseTimeMs(25);
        missLog.setRedisAvailable(true);
        missLog.setInMemoryFallbackUsed(false);
        missLog.setCreatedAt(Instant.now());

        RequestAuditLog hitLog = new RequestAuditLog();
        hitLog.setRequestId(UUID.randomUUID().toString());
        hitLog.setApiKeyHash("hash-1");
        hitLog.setModelRequested("gpt-4o-mini");
        hitLog.setModelUsed("gpt-4o-mini");
        hitLog.setProviderUsed("CACHE_SEMANTIC");
        hitLog.setBackupProviderUsed(false);
        hitLog.setCircuitBreakerState("CLOSED");
        hitLog.setStatus("SUCCESS");
        hitLog.setCacheHit(true);
        hitLog.setCacheType("SEMANTIC");
        hitLog.setSemanticSimilarityScore(0.95);
        hitLog.setOriginalInputTokens(50);
        hitLog.setOptimizedInputTokens(0);
        hitLog.setOutputTokens(20);
        hitLog.setTokensSaved(0);
        hitLog.setTokenReductionPercentage(0.0);
        hitLog.setResponseTimeMs(5);
        hitLog.setRedisAvailable(true);
        hitLog.setInMemoryFallbackUsed(false);
        hitLog.setCreatedAt(Instant.now());

        statisticsService.recordRequest(missLog);
        statisticsService.recordRequest(hitLog);

        var stats = statisticsService.getGatewayStats();
        assertThat(stats.totalRequests()).isEqualTo(2);
        assertThat(stats.successfulRequests()).isEqualTo(2);
        assertThat(stats.semanticCacheHits()).isEqualTo(1);
        assertThat(stats.cacheMisses()).isEqualTo(1);
        assertThat(stats.cacheHitRatePercentage()).isEqualTo(50.0);
        assertThat(stats.totalTokensSaved()).isEqualTo(40);
        assertThat(stats.optimizerTokensSaved()).isEqualTo(40);
        assertThat(stats.cacheInputTokensSaved()).isEqualTo(50);
        assertThat(stats.cacheOutputTokensSaved()).isEqualTo(20);
        assertThat(stats.totalCacheTokensSaved()).isEqualTo(70);
        assertThat(stats.combinedTokensSaved()).isEqualTo(110);
        assertThat(stats.totalInputTokensBeforeOptimization()).isEqualTo(100);
        assertThat(stats.overallTokenReductionPercentage()).isEqualTo(40.0);

        var tokenStats = statisticsService.getTokenStats();
        assertThat(tokenStats.totalInputTokensBeforeOptimization()).isEqualTo(100);
        assertThat(tokenStats.optimizerTokensSaved()).isEqualTo(40);
        assertThat(tokenStats.cacheInputTokensSaved()).isEqualTo(50);
        assertThat(tokenStats.cacheOutputTokensSaved()).isEqualTo(20);
        assertThat(tokenStats.totalCacheTokensSaved()).isEqualTo(70);
        assertThat(tokenStats.combinedTokensSaved()).isEqualTo(110);
        assertThat(tokenStats.tokenReductionPercentage()).isEqualTo(40.0);
        assertThat(tokenStats.historyTokensSaved()).isEqualTo(15);
        assertThat(tokenStats.documentTokensSaved()).isEqualTo(15);
        assertThat(tokenStats.duplicateTokensSaved()).isEqualTo(10);
    }
}
