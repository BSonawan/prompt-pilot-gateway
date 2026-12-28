package com.smartllmgateway.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Stores semantic cache entries along with strict isolation keys:
 * userKey, model, systemPromptHash, chatHistoryHash, and contextHash.
 *
 * <p>In PostgreSQL with pgvector, a native vector(N) column is additionally maintained
 * and queried via cosine distance (<=>). In H2 test runs, embeddingJson enables identical
 * exact cosine similarity evaluation without requiring native pgvector extensions.
 */
@Entity
@Table(
        name = "semantic_cache_entries",
        indexes = {
                @Index(
                        name = "idx_semantic_cache_isolation",
                        columnList = "userKey, model, systemPromptHash, chatHistoryHash, contextHash, generationParamsHash"
                )
        }
)
public class SemanticCacheEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 128)
    private String userKey;

    @Column(nullable = false, length = 128)
    private String model;

    @Column(nullable = false, length = 64)
    private String systemPromptHash;

    @Column(nullable = false, length = 64)
    private String chatHistoryHash;

    @Column(nullable = false, length = 64)
    private String contextHash;

    @Column(nullable = false, length = 64)
    private String generationParamsHash;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String questionText;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String responseText;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String embeddingJson;

    @Column(nullable = false)
    private Instant createdAt;

    public SemanticCacheEntry() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUserKey() {
        return userKey;
    }

    public void setUserKey(String userKey) {
        this.userKey = userKey;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public String getSystemPromptHash() {
        return systemPromptHash;
    }

    public void setSystemPromptHash(String systemPromptHash) {
        this.systemPromptHash = systemPromptHash;
    }

    public String getChatHistoryHash() {
        return chatHistoryHash;
    }

    public void setChatHistoryHash(String chatHistoryHash) {
        this.chatHistoryHash = chatHistoryHash;
    }

    public String getContextHash() {
        return contextHash;
    }

    public void setContextHash(String contextHash) {
        this.contextHash = contextHash;
    }

    public String getGenerationParamsHash() {
        return generationParamsHash;
    }

    public void setGenerationParamsHash(String generationParamsHash) {
        this.generationParamsHash = generationParamsHash;
    }

    public String getQuestionText() {
        return questionText;
    }

    public void setQuestionText(String questionText) {
        this.questionText = questionText;
    }

    public String getResponseText() {
        return responseText;
    }

    public void setResponseText(String responseText) {
        this.responseText = responseText;
    }

    public String getEmbeddingJson() {
        return embeddingJson;
    }

    public void setEmbeddingJson(String embeddingJson) {
        this.embeddingJson = embeddingJson;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
