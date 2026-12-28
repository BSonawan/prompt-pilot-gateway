package com.smartllmgateway.provider;

import com.smartllmgateway.config.GatewayProperties;
import com.smartllmgateway.exception.InvalidProviderResponseException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GeminiLLMProviderTest {

    private MockRestServiceServer mockServer;
    private GeminiLLMProvider provider;

    @BeforeEach
    void setUp() {
        GatewayProperties props = new GatewayProperties();
        props.getProviders().getBackup().setBaseUrl("https://mock.gemini.test/v1beta");
        props.getProviders().getBackup().setApiKey("gemini-test-key");
        props.getProviders().getBackup().setModel("gemini-2.0-flash");

        RestClient.Builder builder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(builder).build();
        provider = new GeminiLLMProvider(props, builder);
    }

    @Test
    void shouldParseGeminiGenerateContentResponseAndUsageMetadata() {
        String responseJson = """
                {
                  "candidates": [
                    {
                      "content": {
                        "parts": [
                          { "text": "Backup answer from Gemini." }
                        ]
                      }
                    }
                  ],
                  "usageMetadata": {
                    "promptTokenCount": 30,
                    "candidatesTokenCount": 8,
                    "totalTokenCount": 38
                  }
                }
                """;

        mockServer.expect(requestTo("https://mock.gemini.test/v1beta/models/gemini-2.0-flash:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "gemini-test-key"))
                .andRespond(withSuccess(responseJson, MediaType.APPLICATION_JSON));

        LLMRequest req = new LLMRequest("r1", "gemini-2.0-flash", "System", List.of(), List.of(), null, "Hello", 128, 0.2);
        LLMResponse resp = provider.generate(req);

        assertThat(resp.content()).isEqualTo("Backup answer from Gemini.");
        assertThat(resp.providerName()).isEqualTo("gemini");
        assertThat(resp.providerInputTokens()).isEqualTo(30);
        assertThat(resp.providerOutputTokens()).isEqualTo(8);
        assertThat(resp.providerTotalTokens()).isEqualTo(38);
    }

    @Test
    void shouldThrowInvalidResponseWhenCandidatesMissing() {
        mockServer.expect(requestTo("https://mock.gemini.test/v1beta/models/gemini-2.0-flash:generateContent"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        LLMRequest req = new LLMRequest("r2", "gemini-2.0-flash", "", List.of(), List.of(), null, "Hello", 128, 0.2);
        assertThatThrownBy(() -> provider.generate(req))
                .isInstanceOf(InvalidProviderResponseException.class);
    }
}
