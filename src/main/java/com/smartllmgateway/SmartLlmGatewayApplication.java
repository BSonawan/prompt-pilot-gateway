package com.smartllmgateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point for the Smart LLM Gateway Spring Boot application.
 *
 * <p>Execution pipeline:
 * Rate Limiter -> Cache (Exact + Semantic) -> Token Optimizer -> Circuit Breaker -> LLM Provider -> Response
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class SmartLlmGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(SmartLlmGatewayApplication.class, args);
    }
}
