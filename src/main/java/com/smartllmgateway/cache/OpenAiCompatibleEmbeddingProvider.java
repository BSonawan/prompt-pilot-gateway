package com.smartllmgateway.cache;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartllmgateway.config.GatewayProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * Embedding provider supporting real OpenAI-compatible /embeddings endpoints
 * with automatic fallback to LocalHashingEmbeddingProvider when no API key is configured.
 */
@Component("primaryEmbeddingProvider")
public class OpenAiCompatibleEmbeddingProvider implements EmbeddingProvider {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleEmbeddingProvider.class);

    private final GatewayProperties properties;
    private final LocalHashingEmbeddingProvider localFallback;
    private final RestClient.Builder restClientBuilder;

    public OpenAiCompatibleEmbeddingProvider(
            GatewayProperties properties,
            LocalHashingEmbeddingProvider localFallback,
            RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.localFallback = localFallback;
        this.restClientBuilder = restClientBuilder;
    }

    @Override
    public float[] embed(String text) {
        String providerMode = properties.getCache().getEmbeddingProvider();
        String apiKey = properties.getProviders().getPrimary().getApiKey();
        if (!"openai".equalsIgnoreCase(providerMode) || apiKey == null || apiKey.isBlank()) {
            return localFallback.embed(text);
        }

        try {
            String baseUrl = properties.getProviders().getPrimary().getBaseUrl();
            String model = properties.getCache().getOpenaiEmbeddingModel();
            RestClient client = restClientBuilder.baseUrl(baseUrl).build();
            JsonNode response = client.post()
                    .uri("/embeddings")
                    .header("Authorization", "Bearer " + apiKey)
                    .body(Map.of(
                            "model", model,
                            "input", text == null ? "" : text,
                            "dimensions", localFallback.getDimensions()
                    ))
                    .retrieve()
                    .body(JsonNode.class);

            if (response != null && response.has("data") && response.get("data").isArray()
                    && !response.get("data").isEmpty()) {
                JsonNode embArray = response.get("data").get(0).get("embedding");
                if (embArray != null && embArray.isArray()) {
                    float[] vector = new float[embArray.size()];
                    for (int i = 0; i < embArray.size(); i++) {
                        vector[i] = (float) embArray.get(i).asDouble();
                    }
                    return VectorMath.normalize(vector);
                }
            }
            log.warn("OpenAI embeddings returned empty payload; falling back to local embedding provider.");
        } catch (Exception ex) {
            log.warn("OpenAI embeddings call failed ({}); falling back to local embedding provider.", ex.getMessage());
        }
        return localFallback.embed(text);
    }

    @Override
    public int getDimensions() {
        return localFallback.getDimensions();
    }

    @Override
    public String getProviderName() {
        String providerMode = properties.getCache().getEmbeddingProvider();
        String apiKey = properties.getProviders().getPrimary().getApiKey();
        if ("openai".equalsIgnoreCase(providerMode) && apiKey != null && !apiKey.isBlank()) {
            return "openai-" + properties.getCache().getOpenaiEmbeddingModel();
        }
        return localFallback.getProviderName();
    }
}
