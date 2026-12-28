package com.smartllmgateway.controller;

import com.smartllmgateway.dto.ChatRequest;
import com.smartllmgateway.dto.ChatResponse;
import com.smartllmgateway.service.ChatGatewayService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Thin REST controller exposing the primary gateway chat completion endpoint.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Chat Gateway", description = "Main Smart LLM Gateway execution endpoint")
public class ChatController {

    private final ChatGatewayService chatGatewayService;

    public ChatController(ChatGatewayService chatGatewayService) {
        this.chatGatewayService = chatGatewayService;
    }

    @PostMapping("/chat")
    @Operation(summary = "Send a chat request through Rate Limiter -> Smart Cache -> Token Optimizer -> Circuit Breaker -> LLM Provider")
    public ResponseEntity<ChatResponse> chat(
            @Parameter(description = "API key for per-user rate limiting and cache isolation (optional if provided in body)")
            @RequestHeader(value = "X-API-Key", required = false) String apiKeyHeader,
            @Valid @RequestBody ChatRequest request) {

        String resolvedApiKey = (apiKeyHeader != null && !apiKeyHeader.isBlank())
                ? apiKeyHeader.trim()
                : request.apiKey();

        if (resolvedApiKey == null || resolvedApiKey.isBlank()) {
            throw new IllegalArgumentException("API key is required via X-API-Key header or request body apiKey field.");
        }

        ChatResponse response = chatGatewayService.processChat(request, resolvedApiKey);
        return ResponseEntity.ok(response);
    }
}
