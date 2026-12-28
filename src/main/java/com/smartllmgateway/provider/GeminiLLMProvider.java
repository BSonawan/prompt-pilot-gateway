package com.smartllmgateway.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartllmgateway.config.GatewayProperties;
import com.smartllmgateway.dto.ChatMessage;
import com.smartllmgateway.exception.InvalidProviderResponseException;
import com.smartllmgateway.exception.LlmProviderException;
import com.smartllmgateway.exception.ProviderRateLimitException;
import com.smartllmgateway.exception.ProviderTimeoutException;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Backup real LLM provider integrating Google Gemini's generateContent REST API.
 * Reads GEMINI_API_KEY from environment variables and sends credentials via header.
 */
@Component("geminiProvider")
public class GeminiLLMProvider implements LLMProvider {

    private final GatewayProperties properties;
    private final RestClient restClient;

    public GeminiLLMProvider(GatewayProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        GatewayProperties.ProviderSettings settings = properties.getProviders().getBackup();

        String baseUrl = (settings.getBaseUrl() == null || settings.getBaseUrl().isBlank())
                ? "https://generativelanguage.googleapis.com/v1beta"
                : settings.getBaseUrl().trim();

        this.restClient = restClientBuilder
                .clone()
                .baseUrl(baseUrl)
                .build();
    }

    @Override
    public String getProviderName() {
        return "gemini";
    }

    @Override
    public String getDefaultModel() {
        return properties.getProviders().getBackup().getModel();
    }

    @Override
    public boolean isAvailable() {
        String apiKey = properties.getProviders().getBackup().getApiKey();
        return apiKey != null && !apiKey.isBlank();
    }

    @Override
    public LLMResponse generate(LLMRequest request) {
        String apiKey = properties.getProviders().getBackup().getApiKey();
        if (!isAvailable()) {
            throw new LlmProviderException(
                    getProviderName(),
                    503,
                    true,
                    "GEMINI_API_KEY environment variable is not configured for GeminiLLMProvider."
            );
        }

        String model = getDefaultModel();
        Map<String, Object> payload = buildGeminiPayload(request);

        try {
            JsonNode json = restClient.post()
                    .uri("/models/{model}:generateContent", model)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("x-goog-api-key", apiKey.trim())
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);
            return parseResponse(json, model);
        } catch (HttpClientErrorException.TooManyRequests ex) {
            throw new ProviderRateLimitException(getProviderName(), "Gemini API returned 429 Too Many Requests");
        } catch (HttpClientErrorException ex) {
            throw new LlmProviderException(getProviderName(), ex.getStatusCode().value(), false,
                    "Gemini 4xx error: " + ex.getStatusCode(), ex);
        } catch (HttpServerErrorException ex) {
            throw new LlmProviderException(getProviderName(), ex.getStatusCode().value(), true,
                    "Gemini 5xx error: " + ex.getStatusCode(), ex);
        } catch (ResourceAccessException ex) {
            if (ex.getCause() instanceof SocketTimeoutException || (ex.getMessage() != null && ex.getMessage().toLowerCase().contains("timed out"))) {
                throw new ProviderTimeoutException(getProviderName(), "Gemini API request timed out", ex);
            }
            throw new LlmProviderException(getProviderName(), 503, true,
                    "Failed to reach Gemini API: " + ex.getMessage(), ex);
        }
    }

    private Map<String, Object> buildGeminiPayload(LLMRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();

        StringBuilder sys = new StringBuilder();
        if (request.systemPrompt() != null && !request.systemPrompt().isBlank()) {
            sys.append(request.systemPrompt().trim());
        }
        if (request.documents() != null && !request.documents().isEmpty()) {
            if (sys.length() > 0) {
                sys.append("\n\n");
            }
            sys.append("Reference Documents:\n").append(String.join("\n---\n", request.documents()));
        }
        if (request.context() != null && !request.context().isBlank()) {
            if (sys.length() > 0) {
                sys.append("\n\n");
            }
            sys.append("Context:\n").append(request.context().trim());
        }
        if (sys.length() > 0) {
            body.put("systemInstruction", Map.of("parts", List.of(Map.of("text", sys.toString()))));
        }

        List<Map<String, Object>> contents = new ArrayList<>();
        if (request.history() != null) {
            for (ChatMessage msg : request.history()) {
                if (msg != null && msg.content() != null && !msg.content().isBlank()) {
                    String role = "assistant".equalsIgnoreCase(msg.role()) ? "model" : "user";
                    contents.add(Map.of("role", role, "parts", List.of(Map.of("text", msg.content()))));
                }
            }
        }
        contents.add(Map.of("role", "user", "parts", List.of(Map.of("text", request.userPrompt()))));
        body.put("contents", contents);

        Map<String, Object> genConfig = new LinkedHashMap<>();
        if (request.maxOutputTokens() != null) {
            genConfig.put("maxOutputTokens", request.maxOutputTokens());
        }
        if (request.temperature() != null) {
            genConfig.put("temperature", request.temperature());
        }
        if (!genConfig.isEmpty()) {
            body.put("generationConfig", genConfig);
        }

        return body;
    }

    private LLMResponse parseResponse(JsonNode json, String model) {
        if (json == null || !json.has("candidates") || !json.get("candidates").isArray() || json.get("candidates").isEmpty()) {
            throw new InvalidProviderResponseException(getProviderName(), "Missing 'candidates' in Gemini response");
        }
        JsonNode parts = json.get("candidates").get(0).path("content").path("parts");
        if (!parts.isArray() || parts.isEmpty() || !parts.get(0).hasNonNull("text")) {
            throw new InvalidProviderResponseException(getProviderName(), "Missing generated text in Gemini response");
        }

        String text = parts.get(0).get("text").asText();
        Integer promptTokens = null;
        Integer outputTokens = null;
        Integer totalTokens = null;

        if (json.has("usageMetadata") && json.get("usageMetadata").isObject()) {
            JsonNode meta = json.get("usageMetadata");
            if (meta.hasNonNull("promptTokenCount")) {
                promptTokens = meta.get("promptTokenCount").asInt();
            }
            if (meta.hasNonNull("candidatesTokenCount")) {
                outputTokens = meta.get("candidatesTokenCount").asInt();
            }
            if (meta.hasNonNull("totalTokenCount")) {
                totalTokens = meta.get("totalTokenCount").asInt();
            }
        }

        return new LLMResponse(text, model, getProviderName(), promptTokens, outputTokens, totalTokens);
    }
}
