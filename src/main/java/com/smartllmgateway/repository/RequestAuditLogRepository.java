package com.smartllmgateway.repository;

import com.smartllmgateway.entity.RequestAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.Optional;

public interface RequestAuditLogRepository extends JpaRepository<RequestAuditLog, Long> {

    Optional<RequestAuditLog> findByRequestId(String requestId);

    long countByStatus(String status);

    long countByCacheHitTrueAndCacheType(String cacheType);

    long countByCacheHitFalse();

    long countByBackupProviderUsedTrue();

    long countByBackupProviderUsedFalseAndStatus(String status);

    long countByInMemoryFallbackUsedTrue();

    @Query("SELECT COALESCE(SUM(r.originalInputTokens), 0) FROM RequestAuditLog r WHERE r.cacheHit = false")
    long sumOptimizerOriginalInputTokens();

    @Query("SELECT COALESCE(SUM(r.optimizedInputTokens), 0) FROM RequestAuditLog r WHERE r.cacheHit = false")
    long sumOptimizerOptimizedInputTokens();

    @Query("SELECT COALESCE(SUM(r.tokensSaved), 0) FROM RequestAuditLog r WHERE r.cacheHit = false")
    long sumOptimizerTokensSaved();

    @Query("SELECT COALESCE(SUM(r.originalInputTokens), 0) FROM RequestAuditLog r WHERE r.cacheHit = true")
    long sumCacheInputTokensSaved();

    @Query("SELECT COALESCE(SUM(r.outputTokens), 0) FROM RequestAuditLog r WHERE r.cacheHit = true")
    long sumCacheOutputTokensSaved();

    @Query("SELECT COALESCE(SUM(r.actualProviderInputTokens), 0) FROM RequestAuditLog r WHERE r.actualProviderInputTokens IS NOT NULL")
    long sumActualProviderInputTokens();

    @Query("SELECT COALESCE(SUM(r.outputTokens), 0) FROM RequestAuditLog r")
    long sumOutputTokens();

    @Query("SELECT COALESCE(SUM(r.historyTokensSaved), 0) FROM RequestAuditLog r")
    long sumHistoryTokensSaved();

    @Query("SELECT COALESCE(SUM(r.documentTokensSaved), 0) FROM RequestAuditLog r")
    long sumDocumentTokensSaved();

    @Query("SELECT COALESCE(SUM(r.duplicateTokensSaved), 0) FROM RequestAuditLog r")
    long sumDuplicateTokensSaved();

    @Query("SELECT COALESCE(AVG(r.responseTimeMs), 0.0) FROM RequestAuditLog r")
    double averageResponseTimeMs();

    @Query("SELECT COALESCE(SUM(r.estimatedCostUsd), 0) FROM RequestAuditLog r WHERE r.estimatedCostUsd IS NOT NULL")
    BigDecimal sumEstimatedCostUsd();

    @Query("SELECT COALESCE(SUM(r.actualCostUsd), 0) FROM RequestAuditLog r WHERE r.actualCostUsd IS NOT NULL")
    BigDecimal sumActualCostUsd();
}
