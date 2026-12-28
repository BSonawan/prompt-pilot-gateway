package com.smartllmgateway.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger / OpenAPI 3 documentation configuration.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI smartLlmGatewayOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Smart LLM Gateway API")
                        .version("1.0.0")
                        .description("Java 21 + Spring Boot 3 LLM Gateway featuring Bucket4j Rate Limiting, "
                                + "Redis Exact Cache + pgvector Semantic Cache, Measurable Token Optimization, "
                                + "Resilience4j Circuit Breaker, and Real/Fake LLM Provider Routing.")
                        .contact(new Contact().name("Smart LLM Gateway")))
                .addSecurityItem(new SecurityRequirement().addList("ApiKeyHeader"))
                .schemaRequirement("ApiKeyHeader", new SecurityScheme()
                        .name("X-API-Key")
                        .type(SecurityScheme.Type.APIKEY)
                        .in(SecurityScheme.In.HEADER));
    }
}
