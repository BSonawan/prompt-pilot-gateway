package com.smartllmgateway.provider;

import com.smartllmgateway.config.GatewayProperties;
import com.smartllmgateway.exception.InvalidProviderResponseException;
import com.smartllmgateway.exception.ProviderRateLimitException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OpenAICompatibleLLMProviderTest {

    private MockRestServiceServer mockServer;
    private OpenAICompatibleLLMProvider provider;

    @BeforeEach
    void setUp() {
        GatewayProperties props = new GatewayProperties();
        props.getProviders().getPrimary().setBaseUrl("https://mock.openai.test/v1");
        props.getProviders().getPrimary().setApiKey("test-env-key");
        props.getProviders().getPrimary().setModel("gpt-4o-mini");

        RestClient.Builder builder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(builder).build();
        provider = new OpenAICompatibleLLMProvider(props, builder);
    }

    @Test
    void shouldParseSuccessResponseAndProviderTokenUsage() {
        String responseJson = """
                {
                  "id": "chatcmpl-123",
                  "model": "gpt-4o-mini",
                  "choices": [
                    { "message": { "role": "assistant", "content": "Bucket4j uses token buckets." } }
                  ],
                  "usage": {
                    "prompt_tokens": 42,
                    "completion_tokens": 11,
                    "total_tokens": 53
                  }
                }
                """;

        mockServer.expect(requestTo("https://mock.openai.test/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-env-key"))
                .andRespond(withSuccess(responseJson, MediaType.APPLICATION_JSON));

        LLMRequest req = new LLMRequest("r1", "gpt-4o-mini", "Be brief", List.of(), List.of(), null, "Explain Bucket4j", 200, 0.2);
        LLMResponse resp = provider.generate(req);

        assertThat(resp.content()).isEqualTo("Bucket4j uses token buckets.");
        assertThat(resp.providerInputTokens()).isEqualTo(42);
        assertThat(resp.providerOutputTokens()).isEqualTo(11);
        assertThat(resp.providerTotalTokens()).isEqualTo(53);
        mockServer.verify();
    }

    @Test
    void shouldMapUpstream429AndInvalidJsonToCustomExceptions() {
        mockServer.expect(requestTo("https://mock.openai.test/v1/chat/completions"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        LLMRequest req = new LLMRequest("r2", "gpt-4o-mini", "", List.of(), List.of(), null, "Hi", 100, 0.2);
        assertThatThrownBy(() -> provider.generate(req))
                .isInstanceOf(ProviderRateLimitException.class);

        mockServer.reset();
        mockServer.expect(requestTo("https://mock.openai.test/v1/chat/completions"))
                .andRespond(withSuccess("{\"choices\":[]}", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> provider.generate(req))
                .isInstanceOf(InvalidProviderResponseException.class);
    }
}
