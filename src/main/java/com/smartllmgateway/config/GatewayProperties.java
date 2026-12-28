package com.smartllmgateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Strongly typed configuration properties for the Smart LLM Gateway.
 * Bound from application.yml under the "gateway" prefix.
 */
@ConfigurationProperties(prefix = "gateway")
public class GatewayProperties {

    private RateLimiterProperties rateLimiter = new RateLimiterProperties();
    private CacheProperties cache = new CacheProperties();
    private OptimizerProperties optimizer = new OptimizerProperties();
    private ProvidersProperties providers = new ProvidersProperties();

    public RateLimiterProperties getRateLimiter() {
        return rateLimiter;
    }

    public void setRateLimiter(RateLimiterProperties rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    public CacheProperties getCache() {
        return cache;
    }

    public void setCache(CacheProperties cache) {
        this.cache = cache;
    }

    public OptimizerProperties getOptimizer() {
        return optimizer;
    }

    public void setOptimizer(OptimizerProperties optimizer) {
        this.optimizer = optimizer;
    }

    public ProvidersProperties getProviders() {
        return providers;
    }

    public void setProviders(ProvidersProperties providers) {
        this.providers = providers;
    }

    public static class RateLimiterProperties {
        private long capacity = 20;
        private long refillTokens = 20;
        private long refillPeriodSeconds = 60;
        private String keyPrefix = "gateway:ratelimit:";

        public long getCapacity() {
            return capacity;
        }

        public void setCapacity(long capacity) {
            this.capacity = capacity;
        }

        public long getRefillTokens() {
            return refillTokens;
        }

        public void setRefillTokens(long refillTokens) {
            this.refillTokens = refillTokens;
        }

        public long getRefillPeriodSeconds() {
            return refillPeriodSeconds;
        }

        public void setRefillPeriodSeconds(long refillPeriodSeconds) {
            this.refillPeriodSeconds = refillPeriodSeconds;
        }

        public String getKeyPrefix() {
            return keyPrefix;
        }

        public void setKeyPrefix(String keyPrefix) {
            this.keyPrefix = keyPrefix;
        }
    }

    public static class CacheProperties {
        private boolean exactCacheEnabled = true;
        private boolean semanticCacheEnabled = true;
        private long exactCacheTtlSeconds = 3600;
        private long semanticCacheTtlSeconds = 86400;
        private double semanticSimilarityThreshold = 0.90;
        private int embeddingDimensions = 384;
        private String embeddingProvider = "local";
        private String openaiEmbeddingModel = "text-embedding-3-small";

        public boolean isExactCacheEnabled() {
            return exactCacheEnabled;
        }

        public void setExactCacheEnabled(boolean exactCacheEnabled) {
            this.exactCacheEnabled = exactCacheEnabled;
        }

        public boolean isSemanticCacheEnabled() {
            return semanticCacheEnabled;
        }

        public void setSemanticCacheEnabled(boolean semanticCacheEnabled) {
            this.semanticCacheEnabled = semanticCacheEnabled;
        }

        public long getExactCacheTtlSeconds() {
            return exactCacheTtlSeconds;
        }

        public void setExactCacheTtlSeconds(long exactCacheTtlSeconds) {
            this.exactCacheTtlSeconds = exactCacheTtlSeconds;
        }

        public long getSemanticCacheTtlSeconds() {
            return semanticCacheTtlSeconds;
        }

        public void setSemanticCacheTtlSeconds(long semanticCacheTtlSeconds) {
            this.semanticCacheTtlSeconds = semanticCacheTtlSeconds;
        }

        public double getSemanticSimilarityThreshold() {
            return semanticSimilarityThreshold;
        }

        public void setSemanticSimilarityThreshold(double semanticSimilarityThreshold) {
            this.semanticSimilarityThreshold = semanticSimilarityThreshold;
        }

        public int getEmbeddingDimensions() {
            return embeddingDimensions;
        }

        public void setEmbeddingDimensions(int embeddingDimensions) {
            this.embeddingDimensions = embeddingDimensions;
        }

        public String getEmbeddingProvider() {
            return embeddingProvider;
        }

        public void setEmbeddingProvider(String embeddingProvider) {
            this.embeddingProvider = embeddingProvider;
        }

        public String getOpenaiEmbeddingModel() {
            return openaiEmbeddingModel;
        }

        public void setOpenaiEmbeddingModel(String openaiEmbeddingModel) {
            this.openaiEmbeddingModel = openaiEmbeddingModel;
        }
    }

    public static class OptimizerProperties {
        private boolean optimizationEnabled = true;
        private boolean chatHistoryOptimizationEnabled = true;
        private boolean documentOptimizationEnabled = true;
        private boolean duplicateRemovalEnabled = true;
        private boolean responseLengthControlEnabled = true;
        private int keepRecentMessages = 4;
        private int maxDocumentSections = 3;
        private double minDocumentSectionScore = 0.05;
        private int defaultMaxOutputTokens = 512;
        private int maxInputTokens = 4096;
        private boolean appendConcisePromptInstruction = false;

        public boolean isOptimizationEnabled() {
            return optimizationEnabled;
        }

        public void setOptimizationEnabled(boolean optimizationEnabled) {
            this.optimizationEnabled = optimizationEnabled;
        }

        public boolean isChatHistoryOptimizationEnabled() {
            return chatHistoryOptimizationEnabled;
        }

        public void setChatHistoryOptimizationEnabled(boolean chatHistoryOptimizationEnabled) {
            this.chatHistoryOptimizationEnabled = chatHistoryOptimizationEnabled;
        }

        public boolean isDocumentOptimizationEnabled() {
            return documentOptimizationEnabled;
        }

        public void setDocumentOptimizationEnabled(boolean documentOptimizationEnabled) {
            this.documentOptimizationEnabled = documentOptimizationEnabled;
        }

        public boolean isDuplicateRemovalEnabled() {
            return duplicateRemovalEnabled;
        }

        public void setDuplicateRemovalEnabled(boolean duplicateRemovalEnabled) {
            this.duplicateRemovalEnabled = duplicateRemovalEnabled;
        }

        public boolean isResponseLengthControlEnabled() {
            return responseLengthControlEnabled;
        }

        public void setResponseLengthControlEnabled(boolean responseLengthControlEnabled) {
            this.responseLengthControlEnabled = responseLengthControlEnabled;
        }

        public int getKeepRecentMessages() {
            return keepRecentMessages;
        }

        public void setKeepRecentMessages(int keepRecentMessages) {
            this.keepRecentMessages = keepRecentMessages;
        }

        public int getMaxDocumentSections() {
            return maxDocumentSections;
        }

        public void setMaxDocumentSections(int maxDocumentSections) {
            this.maxDocumentSections = maxDocumentSections;
        }

        public double getMinDocumentSectionScore() {
            return minDocumentSectionScore;
        }

        public void setMinDocumentSectionScore(double minDocumentSectionScore) {
            this.minDocumentSectionScore = minDocumentSectionScore;
        }

        public int getDefaultMaxOutputTokens() {
            return defaultMaxOutputTokens;
        }

        public void setDefaultMaxOutputTokens(int defaultMaxOutputTokens) {
            this.defaultMaxOutputTokens = defaultMaxOutputTokens;
        }

        public int getMaxInputTokens() {
            return maxInputTokens;
        }

        public void setMaxInputTokens(int maxInputTokens) {
            this.maxInputTokens = maxInputTokens;
        }

        public boolean isAppendConcisePromptInstruction() {
            return appendConcisePromptInstruction;
        }

        public void setAppendConcisePromptInstruction(boolean appendConcisePromptInstruction) {
            this.appendConcisePromptInstruction = appendConcisePromptInstruction;
        }
    }

    public static class ProvidersProperties {
        private ProviderSettings primary = new ProviderSettings();
        private ProviderSettings backup = new ProviderSettings();

        public ProviderSettings getPrimary() {
            return primary;
        }

        public void setPrimary(ProviderSettings primary) {
            this.primary = primary;
        }

        public ProviderSettings getBackup() {
            return backup;
        }

        public void setBackup(ProviderSettings backup) {
            this.backup = backup;
        }
    }

    public static class ProviderSettings {
        private String type = "fake";
        private String name = "primary-llm";
        private String baseUrl = "";
        private String apiKey = "";
        private String model = "gpt-4o-mini";
        private int timeoutMs = 15000;

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public int getTimeoutMs() {
            return timeoutMs;
        }

        public void setTimeoutMs(int timeoutMs) {
            this.timeoutMs = timeoutMs;
        }
    }
}
