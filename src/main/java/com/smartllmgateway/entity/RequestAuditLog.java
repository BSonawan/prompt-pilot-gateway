package com.smartllmgateway.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Historical audit record stored in PostgreSQL for every gateway request.
 */
@Entity
@Table(
        name = "request_audit_logs",
        indexes = {
                @Index(name = "idx_audit_request_id", columnList = "requestId", unique = true),
                @Index(name = "idx_audit_created_at", columnList = "createdAt")
        }
)
public class RequestAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String requestId;

    @Column(nullable = false, length = 128)
    private String apiKeyHash;

    @Column(length = 128)
    private String modelRequested;

    @Column(length = 128)
    private String modelUsed;

    @Column(length = 64)
    private String providerUsed;

    private boolean backupProviderUsed;

    @Column(length = 32)
    private String circuitBreakerState;

    @Column(nullable = false, length = 32)
    private String status;

    private boolean cacheHit;

    @Column(length = 32)
    private String cacheType;

    private Double semanticSimilarityScore;

    private int originalInputTokens;
    private int optimizedInputTokens;
    private Integer actualProviderInputTokens;
    private int outputTokens;
    private int tokensSaved;
    private double tokenReductionPercentage;

    private int historyTokensSaved;
    private int documentTokensSaved;
    private int duplicateTokensSaved;

    @Column(precision = 18, scale = 8)
    private BigDecimal estimatedCostUsd;

    @Column(precision = 18, scale = 8)
    private BigDecimal actualCostUsd;

    private long responseTimeMs;
    private boolean redisAvailable;
    private boolean inMemoryFallbackUsed;

    @Column(length = 512)
    private String errorMessage;

    @Column(nullable = false)
    private Instant createdAt;

    public RequestAuditLog() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getRequestId() {
        return requestId;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
    }

    public String getApiKeyHash() {
        return apiKeyHash;
    }

    public void setApiKeyHash(String apiKeyHash) {
        this.apiKeyHash = apiKeyHash;
    }

    public String getModelRequested() {
        return modelRequested;
    }

    public void setModelRequested(String modelRequested) {
        this.modelRequested = modelRequested;
    }

    public String getModelUsed() {
        return modelUsed;
    }

    public void setModelUsed(String modelUsed) {
        this.modelUsed = modelUsed;
    }

    public String getProviderUsed() {
        return providerUsed;
    }

    public void setProviderUsed(String providerUsed) {
        this.providerUsed = providerUsed;
    }

    public boolean isBackupProviderUsed() {
        return backupProviderUsed;
    }

    public void setBackupProviderUsed(boolean backupProviderUsed) {
        this.backupProviderUsed = backupProviderUsed;
    }

    public String getCircuitBreakerState() {
        return circuitBreakerState;
    }

    public void setCircuitBreakerState(String circuitBreakerState) {
        this.circuitBreakerState = circuitBreakerState;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public boolean isCacheHit() {
        return cacheHit;
    }

    public void setCacheHit(boolean cacheHit) {
        this.cacheHit = cacheHit;
    }

    public String getCacheType() {
        return cacheType;
    }

    public void setCacheType(String cacheType) {
        this.cacheType = cacheType;
    }

    public Double getSemanticSimilarityScore() {
        return semanticSimilarityScore;
    }

    public void setSemanticSimilarityScore(Double semanticSimilarityScore) {
        this.semanticSimilarityScore = semanticSimilarityScore;
    }

    public int getOriginalInputTokens() {
        return originalInputTokens;
    }

    public void setOriginalInputTokens(int originalInputTokens) {
        this.originalInputTokens = originalInputTokens;
    }

    public int getOptimizedInputTokens() {
        return optimizedInputTokens;
    }

    public void setOptimizedInputTokens(int optimizedInputTokens) {
        this.optimizedInputTokens = optimizedInputTokens;
    }

    public Integer getActualProviderInputTokens() {
        return actualProviderInputTokens;
    }

    public void setActualProviderInputTokens(Integer actualProviderInputTokens) {
        this.actualProviderInputTokens = actualProviderInputTokens;
    }

    public int getOutputTokens() {
        return outputTokens;
    }

    public void setOutputTokens(int outputTokens) {
        this.outputTokens = outputTokens;
    }

    public int getTokensSaved() {
        return tokensSaved;
    }

    public void setTokensSaved(int tokensSaved) {
        this.tokensSaved = tokensSaved;
    }

    public double getTokenReductionPercentage() {
        return tokenReductionPercentage;
    }

    public void setTokenReductionPercentage(double tokenReductionPercentage) {
        this.tokenReductionPercentage = tokenReductionPercentage;
    }

    public int getHistoryTokensSaved() {
        return historyTokensSaved;
    }

    public void setHistoryTokensSaved(int historyTokensSaved) {
        this.historyTokensSaved = historyTokensSaved;
    }

    public int getDocumentTokensSaved() {
        return documentTokensSaved;
    }

    public void setDocumentTokensSaved(int documentTokensSaved) {
        this.documentTokensSaved = documentTokensSaved;
    }

    public int getDuplicateTokensSaved() {
        return duplicateTokensSaved;
    }

    public void setDuplicateTokensSaved(int duplicateTokensSaved) {
        this.duplicateTokensSaved = duplicateTokensSaved;
    }

    public BigDecimal getEstimatedCostUsd() {
        return estimatedCostUsd;
    }

    public void setEstimatedCostUsd(BigDecimal estimatedCostUsd) {
        this.estimatedCostUsd = estimatedCostUsd;
    }

    public BigDecimal getActualCostUsd() {
        return actualCostUsd;
    }

    public void setActualCostUsd(BigDecimal actualCostUsd) {
        this.actualCostUsd = actualCostUsd;
    }

    public long getResponseTimeMs() {
        return responseTimeMs;
    }

    public void setResponseTimeMs(long responseTimeMs) {
        this.responseTimeMs = responseTimeMs;
    }

    public boolean isRedisAvailable() {
        return redisAvailable;
    }

    public void setRedisAvailable(boolean redisAvailable) {
        this.redisAvailable = redisAvailable;
    }

    public boolean isInMemoryFallbackUsed() {
        return inMemoryFallbackUsed;
    }

    public void setInMemoryFallbackUsed(boolean inMemoryFallbackUsed) {
        this.inMemoryFallbackUsed = inMemoryFallbackUsed;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
