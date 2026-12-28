package com.smartllmgateway.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartllmgateway.circuitbreaker.LlmCircuitBreakerService;
import com.smartllmgateway.config.GatewayProperties;
import com.smartllmgateway.dto.ChatMessage;
import com.smartllmgateway.dto.ChatRequest;
import com.smartllmgateway.dto.OptimizerConfigDto;
import com.smartllmgateway.dto.OptimizerOverridesDto;
import com.smartllmgateway.limiter.TokenBucketRateLimiterService;
import com.smartllmgateway.provider.FakeLLMProvider;
import com.smartllmgateway.provider.LLMProviderRouter;
import com.smartllmgateway.repository.RequestAuditLogRepository;
import com.smartllmgateway.repository.SemanticCacheRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GatewayControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RequestAuditLogRepository auditRepository;

    @Autowired
    private SemanticCacheRepository semanticCacheRepository;

    @Autowired
    private TokenBucketRateLimiterService rateLimiterService;

    @Autowired
    private LlmCircuitBreakerService circuitBreakerService;

    @Autowired
    private LLMProviderRouter providerRouter;

    @Autowired
    private GatewayProperties properties;

    @BeforeEach
    void setUp() {
        auditRepository.deleteAll();
        semanticCacheRepository.deleteAll();
        rateLimiterService.clearLocalBuckets();
        circuitBreakerService.reset();
        providerRouter.getFakePrimaryProvider().resetCountersAndFailures();
        providerRouter.getFakeBackupProvider().resetCountersAndFailures();
        properties.getRateLimiter().setCapacity(20);
        properties.getRateLimiter().setRefillTokens(20);
    }

    @Test
    void shouldExecuteFullPipelineVerifyTokenSavingsAndServeSubsequentSemanticCacheHit() throws Exception {
        ChatRequest req = new ChatRequest(
                null,
                "gpt-4o-mini",
                "You are a concise Java mentor.",
                "How does Bucket4j token bucket rate limiting work?",
                List.of(
                        new ChatMessage("user", "Hello mentor"),
                        new ChatMessage("assistant", "Hello!"),
                        new ChatMessage("user", "Let us learn Spring Boot"),
                        new ChatMessage("assistant", "Sure"),
                        new ChatMessage("user", "Let us learn Redis"),
                        new ChatMessage("assistant", "Sure")
                ),
                List.of(
                        "# Bucket4j Guide\nBucket4j implements token bucket rate limiting in Redis.\n\nBucket4j implements token bucket rate limiting in Redis.",
                        "# Cafeteria\nLunch is served at 12:30 PM daily."
                ),
                null,
                true,
                0.85,
                256,
                0.2,
                null
        );

        // First call -> cache miss -> Optimizer reduces tokens -> FakePrimary responds
        mockMvc.perform(post("/api/v1/chat")
                        .header("X-API-Key", "integration-key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestId", notNullValue()))
                .andExpect(jsonPath("$.cacheHit").value(false))
                .andExpect(jsonPath("$.providerUsed").value("fake-primary"))
                .andExpect(jsonPath("$.tokenUsage.tokensSavedByOptimization", greaterThan(0)))
                .andExpect(jsonPath("$.tokenUsage.tokensSavedByCache").value(0))
                .andExpect(jsonPath("$.tokenUsage.tokenReductionPercentage", greaterThan(0.0)));

        // Identical request -> Semantic/Exact Cache Hit!
        mockMvc.perform(post("/api/v1/chat")
                        .header("X-API-Key", "integration-key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cacheHit").value(true))
                .andExpect(jsonPath("$.tokenUsage.tokensSavedByOptimization").value(0))
                .andExpect(jsonPath("$.tokenUsage.tokensSavedByCache", greaterThan(0)));

        // Verify all monitoring REST endpoints
        mockMvc.perform(get("/api/v1/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRequests").value(2))
                .andExpect(jsonPath("$.optimizerTokensSaved", greaterThan(0)))
                .andExpect(jsonPath("$.totalCacheTokensSaved", greaterThan(0)));

        mockMvc.perform(get("/api/v1/stats/tokens"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTokensSaved", greaterThan(0)))
                .andExpect(jsonPath("$.optimizerTokensSaved", greaterThan(0)))
                .andExpect(jsonPath("$.cacheInputTokensSaved", greaterThan(0)))
                .andExpect(jsonPath("$.cacheOutputTokensSaved", greaterThan(0)))
                .andExpect(jsonPath("$.totalCacheTokensSaved", greaterThan(0)))
                .andExpect(jsonPath("$.combinedTokensSaved", greaterThan(0)));

        mockMvc.perform(get("/api/v1/stats/cache"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cacheMisses").value(1));

        mockMvc.perform(get("/api/v1/stats/redis"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/circuit-breaker"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("CLOSED"));

        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.postgresAvailable").value(true));
    }

    @Test
    void shouldReturnHttp429WhenRateLimitExceededAndHttp400OnValidationErrors() throws Exception {
        // 1. Validation error: blank prompt
        ChatRequest invalidPrompt = new ChatRequest("key", "gpt-4o-mini", "", "   ", null, null, null, true, null, null, null, null);
        mockMvc.perform(post("/api/v1/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidPrompt)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.prompt", notNullValue()));

        // 2. Missing API Key
        ChatRequest missingKey = new ChatRequest(null, "gpt-4o-mini", "", "Valid prompt", null, null, null, true, null, null, null, null);
        mockMvc.perform(post("/api/v1/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(missingKey)))
                .andExpect(status().isBadRequest());

        // 3. Enforce HTTP 429 on tight bucket capacity
        properties.getRateLimiter().setCapacity(2);
        properties.getRateLimiter().setRefillTokens(2);
        rateLimiterService.clearLocalBuckets();

        ChatRequest validReq = new ChatRequest(null, "gpt-4o-mini", "", "Hello", null, null, null, false, null, 64, 0.2,
                new OptimizerOverridesDto(false, null, null, null, null, null, null, null, null, null));

        mockMvc.perform(post("/api/v1/chat")
                        .header("X-API-Key", "tight-limit-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validReq)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/chat")
                        .header("X-API-Key", "tight-limit-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validReq)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/chat")
                        .header("X-API-Key", "tight-limit-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validReq)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message", containsString("2 requests")));
    }

    @Test
    void shouldFailoverToBackupProviderWhenPrimaryFailsAndUpdateOptimizerConfig() throws Exception {
        providerRouter.getFakePrimaryProvider().setFailureMode(FakeLLMProvider.FailureMode.TIMEOUT);

        ChatRequest req = new ChatRequest(
                null, "gpt-4o-mini", "", "Trigger backup failover",
                null, null, null, false, null, 128, 0.2, null
        );

        mockMvc.perform(post("/api/v1/chat")
                        .header("X-API-Key", "failover-test-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.backupProviderUsed").value(true))
                .andExpect(jsonPath("$.providerUsed").value("fake-backup"));

        OptimizerConfigDto newCfg = new OptimizerConfigDto(true, true, false, true, true, 3, 2, 0.1, 256, 2048, false);
        mockMvc.perform(post("/api/v1/optimizer/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(newCfg)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentOptimizationEnabled").value(false))
                .andExpect(jsonPath("$.defaultMaxOutputTokens").value(256))
                .andExpect(jsonPath("$.maxInputTokens").value(2048));
    }

    @Test
    void shouldTrimInputToMaxInputTokensAndReturn422WhenProtectedContentExceedsBudget() throws Exception {
        String codeBlock = """
                ```java
                int bucketCapacity = 20;
                ```""";

        ChatRequest trimmableReq = new ChatRequest(
                null,
                "gpt-4o-mini",
                "Be concise and direct.",
                "How is bucketCapacity set?",
                List.of(new ChatMessage("user", "[IMPORTANT] Always report bucketCapacity.")),
                List.of("Configuration guide:\n\n" + codeBlock),
                "Extra non-essential background description covering building architecture, coffee machines, "
                        + "parking lots, office chairs, whiteboards, projectors, and conference rooms across all floors.",
                false,
                null,
                128,
                0.2,
                new OptimizerOverridesDto(true, true, true, true, true, 4, 3, 128, 85, false)
        );

        mockMvc.perform(post("/api/v1/chat")
                        .header("X-API-Key", "budget-trim-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(trimmableReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenUsage.originalEstimatedInputTokens", greaterThan(85)))
                .andExpect(jsonPath("$.tokenUsage.optimizedEstimatedInputTokens", lessThanOrEqualTo(85)))
                .andExpect(jsonPath("$.tokenUsage.budgetTokensSaved", greaterThan(0)));

        ChatRequest overBudgetProtectedReq = new ChatRequest(
                null,
                "gpt-4o-mini",
                "Mandatory system instruction covering strict compliance and audit trail requirements.",
                "Summarize the full bucketCapacity configuration and audit rules.",
                List.of(new ChatMessage("user", "[IMPORTANT] Never omit compliance rules.")),
                List.of(codeBlock),
                null,
                false,
                null,
                128,
                0.2,
                new OptimizerOverridesDto(true, true, true, true, true, 4, 3, 128, 20, false)
        );

        mockMvc.perform(post("/api/v1/chat")
                        .header("X-API-Key", "budget-reject-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(overBudgetProtectedReq)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.message", containsString("maxInputTokens budget of 20")));
    }
}
