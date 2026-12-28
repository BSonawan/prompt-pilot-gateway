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
 * Primary real LLM provider supporting OpenAI and any OpenAI-compatible API
 * (Groq, OpenRouter, Together, local Ollama /v1).
 * Reads credentials strictly from environment-bound configuration properties.
 */
@Component("openAiCompatibleProvider")
public class OpenAICompatibleLLMProvider implements LLMProvider {

    private final GatewayProperties properties;
    private final RestClient restClient;

    public OpenAICompatibleLLMProvider(GatewayProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        GatewayProperties.ProviderSettings settings = properties.getProviders().getPrimary();

        String baseUrl = (settings.getBaseUrl() == null || settings.getBaseUrl().isBlank())
                ? "https://api.openai.com/v1"
                : settings.getBaseUrl().trim();

        this.restClient = restClientBuilder
                .clone()
                .baseUrl(baseUrl)
                .build();
    }

    @Override
    public String getProviderName() {
        return "openai-compatible";
    }

    @Override
    public String getDefaultModel() {
        return properties.getProviders().getPrimary().getModel();
    }

    @Override
    public boolean isAvailable() {
        String apiKey = properties.getProviders().getPrimary().getApiKey();
        String baseUrl = properties.getProviders().getPrimary().getBaseUrl();
        boolean isLocalOllama = baseUrl != null && (baseUrl.contains("localhost") || baseUrl.contains("127.0.0.1"));
        return isLocalOllama || (apiKey != null && !apiKey.isBlank());
    }

    @Override
    public LLMResponse generate(LLMRequest request) {
        String apiKey = properties.getProviders().getPrimary().getApiKey();
        if (!isAvailable()) {
            throw new LlmProviderException(
                    getProviderName(),
                    503,
                    true,
                    "OPENAI_API_KEY environment variable is not configured for OpenAICompatibleLLMProvider."
            );
        }

        String model = (request.model() != null && !request.model().isBlank())
                ? request.model()
                : getDefaultModel();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", buildMessagesPayload(request));
        if (request.maxOutputTokens() != null) {
            body.put("max_tokens", request.maxOutputTokens());
        }
        if (request.temperature() != null) {
            body.put("temperature", request.temperature());
        }

        try {
            RestClient.RequestBodySpec spec = restClient.post()
                    .uri("/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON);

            if (apiKey != null && !apiKey.isBlank()) {
                spec = spec.header("Authorization", "Bearer " + apiKey.trim());
            }

            JsonNode json = spec.body(body).retrieve().body(JsonNode.class);
            return parseResponse(json, model);
        } catch (HttpClientErrorException.TooManyRequests ex) {
            throw new ProviderRateLimitException(getProviderName(), "Upstream provider returned 429 Too Many Requests");
        } catch (HttpClientErrorException ex) {
            throw new LlmProviderException(getProviderName(), ex.getStatusCode().value(), false,
                    "Upstream 4xx error: " + ex.getStatusCode(), ex);
        } catch (HttpServerErrorException ex) {
            throw new LlmProviderException(getProviderName(), ex.getStatusCode().value(), true,
                    "Upstream 5xx error: " + ex.getStatusCode(), ex);
        } catch (ResourceAccessException ex) {
            if (ex.getCause() instanceof SocketTimeoutException || (ex.getMessage() != null && ex.getMessage().toLowerCase().contains("timed out"))) {
                throw new ProviderTimeoutException(getProviderName(), "OpenAI-compatible API request timed out", ex);
            }
            throw new LlmProviderException(getProviderName(), 503, true,
                    "Failed to reach OpenAI-compatible API: " + ex.getMessage(), ex);
        }
    }

    private List<Map<String, String>> buildMessagesPayload(LLMRequest request) {
        List<Map<String, String>> messages = new ArrayList<>();

        StringBuilder systemBuilder = new StringBuilder();
        if (request.systemPrompt() != null && !request.systemPrompt().isBlank()) {
            systemBuilder.append(request.systemPrompt().trim());
        }
        if (request.documents() != null && !request.documents().isEmpty()) {
            if (systemBuilder.length() > 0) {
                systemBuilder.append("\n\n");
            }
            systemBuilder.append("Relevant Reference Documents:\n")
                    .append(String.join("\n---\n", request.documents()));
        }
        if (request.context() != null && !request.context().isBlank()) {
            if (systemBuilder.length() > 0) {
                systemBuilder.append("\n\n");
            }
            systemBuilder.append("Additional Context:\n").append(request.context().trim());
        }

        if (systemBuilder.length() > 0) {
            messages.add(Map.of("role", "system", "content", systemBuilder.toString()));
        }

        if (request.history() != null) {
            for (ChatMessage msg : request.history()) {
                if (msg != null && msg.content() != null && !msg.content().isBlank()) {
                    messages.add(Map.of("role", msg.role(), "content", msg.content()));
                }
            }
        }

        messages.add(Map.of("role", "user", "content", request.userPrompt()));
        return messages;
    }

    private LLMResponse parseResponse(JsonNode json, String requestedModel) {
        if (json == null || !json.has("choices") || !json.get("choices").isArray() || json.get("choices").isEmpty()) {
            throw new InvalidProviderResponseException(getProviderName(), "Missing 'choices' array in provider response");
        }

        JsonNode messageNode = json.get("choices").get(0).get("message");
        if (messageNode == null || !messageNode.has("content") || messageNode.get("content").isNull()) {
            throw new InvalidProviderResponseException(getProviderName(), "Missing message content in provider response");
        }

        String content = messageNode.get("content").asText();
        String modelUsed = json.hasNonNull("model") ? json.get("model").asText() : requestedModel;

        Integer promptTokens = null;
        Integer completionTokens = null;
        Integer totalTokens = null;

        if (json.has("usage") && json.get("usage").isObject()) {
            JsonNode usage = json.get("usage");
            if (usage.hasNonNull("prompt_tokens")) {
                promptTokens = usage.get("prompt_tokens").asInt();
            }
            if (usage.hasNonNull("completion_tokens")) {
                completionTokens = usage.get("completion_tokens").asInt();
            }
            if (usage.hasNonNull("total_tokens")) {
                totalTokens = usage.get("total_tokens").asInt();
            }
        }

        return new LLMResponse(content, modelUsed, getProviderName(), promptTokens, completionTokens, totalTokens);
    }
}
