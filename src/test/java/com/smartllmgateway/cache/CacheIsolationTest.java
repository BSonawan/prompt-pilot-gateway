package com.smartllmgateway.cache;

import com.smartllmgateway.dto.ChatMessage;
import com.smartllmgateway.dto.ChatRequest;
import com.smartllmgateway.repository.PgVectorSemanticCacheStore;
import com.smartllmgateway.repository.SemanticCacheRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class CacheIsolationTest {

    @Autowired
    private SmartCacheService smartCacheService;

    @Autowired
    private SemanticCacheRepository semanticCacheRepository;

    @Autowired
    private PgVectorSemanticCacheStore vectorStore;

    @BeforeEach
    void clearCache() {
        semanticCacheRepository.deleteAll();
    }

    @Test
    void shouldIsolateCacheByUserSystemPromptModelChatHistoryAndContext() {
        ChatRequest baseRequest = new ChatRequest(
                "user-alpha",
                "gpt-4o-mini",
                "You are a concise Java tutor.",
                "What is Spring Boot?",
                List.of(new ChatMessage("user", "We are discussing Java frameworks.")),
                List.of("Spring Boot simplifies Spring development."),
                "MCA interview context",
                true,
                0.85,
                256,
                0.2,
                null
        );

        smartCacheService.store("user-alpha", "gpt-4o-mini", baseRequest, "Spring Boot answer for Alpha", "gpt-4o-mini");

        // Same user & exact same metadata -> semantic/exact hit
        ChatRequest sameUserParaphrase = new ChatRequest(
                "user-alpha", "gpt-4o-mini", "You are a concise Java tutor.",
                "Explain what Spring Boot is",
                baseRequest.history(), baseRequest.documents(), baseRequest.context(),
                true, 0.70, 256, 0.2, null
        );
        CacheLookupResult sameUserHit = smartCacheService.lookup("user-alpha", "gpt-4o-mini", sameUserParaphrase);
        assertThat(sameUserHit.hit()).isTrue();
        assertThat(sameUserHit.cachedAnswer()).isEqualTo("Spring Boot answer for Alpha");

        // 1. Different User / API Key isolation
        CacheLookupResult diffUser = smartCacheService.lookup("user-beta", "gpt-4o-mini", baseRequest);
        assertThat(diffUser.hit()).isFalse();

        // 2. Different System Prompt isolation
        ChatRequest diffSystemPrompt = new ChatRequest(
                "user-alpha", "gpt-4o-mini", "Explain like I am 5 years old.",
                baseRequest.prompt(), baseRequest.history(), baseRequest.documents(),
                baseRequest.context(), true, 0.85, 256, 0.2, null
        );
        assertThat(smartCacheService.lookup("user-alpha", "gpt-4o-mini", diffSystemPrompt).hit()).isFalse();

        // 3. Different Model isolation
        assertThat(smartCacheService.lookup("user-alpha", "gpt-4o", baseRequest).hit()).isFalse();

        // 4. Different Chat History isolation
        ChatRequest diffHistory = new ChatRequest(
                "user-alpha", "gpt-4o-mini", baseRequest.systemPrompt(),
                baseRequest.prompt(), List.of(new ChatMessage("user", "We are discussing Python Django.")),
                baseRequest.documents(), baseRequest.context(), true, 0.85, 256, 0.2, null
        );
        assertThat(smartCacheService.lookup("user-alpha", "gpt-4o-mini", diffHistory).hit()).isFalse();

        // 5. Different Context / Document isolation
        ChatRequest diffContext = new ChatRequest(
                "user-alpha", "gpt-4o-mini", baseRequest.systemPrompt(),
                baseRequest.prompt(), baseRequest.history(),
                List.of("Completely different reference document."),
                baseRequest.context(), true, 0.85, 256, 0.2, null
        );
        assertThat(smartCacheService.lookup("user-alpha", "gpt-4o-mini", diffContext).hit()).isFalse();

        // 6. Different maxOutputTokens isolation (paraphrased question must still miss)
        ChatRequest diffMaxOutputTokens = new ChatRequest(
                "user-alpha", "gpt-4o-mini", baseRequest.systemPrompt(),
                "Explain what Spring Boot is", baseRequest.history(),
                baseRequest.documents(), baseRequest.context(), true, 0.70, 128, 0.2, null
        );
        assertThat(smartCacheService.lookup("user-alpha", "gpt-4o-mini", diffMaxOutputTokens).hit()).isFalse();

        // 7. Different temperature isolation (paraphrased question must still miss)
        ChatRequest diffTemperature = new ChatRequest(
                "user-alpha", "gpt-4o-mini", baseRequest.systemPrompt(),
                "Explain what Spring Boot is", baseRequest.history(),
                baseRequest.documents(), baseRequest.context(), true, 0.70, 256, 1.5, null
        );
        assertThat(smartCacheService.lookup("user-alpha", "gpt-4o-mini", diffTemperature).hit()).isFalse();
    }

    @Test
    void shouldNeverReuseCacheWhenCachingIsDisabledPerRequest() {
        ChatRequest req = new ChatRequest(
                "user-cache-toggle", "gpt-4o-mini", "", "Explain Redis",
                null, null, null, true, 0.85, 256, 0.2, null
        );
        smartCacheService.store("user-cache-toggle", "gpt-4o-mini", req, "Cached Redis answer", "gpt-4o-mini");

        ChatRequest cacheDisabledReq = new ChatRequest(
                "user-cache-toggle", "gpt-4o-mini", "", "Explain Redis",
                null, null, null, false, 0.85, 256, 0.2, null
        );
        CacheLookupResult res = smartCacheService.lookup("user-cache-toggle", "gpt-4o-mini", cacheDisabledReq);
        assertThat(res.hit()).isFalse();
    }
}
