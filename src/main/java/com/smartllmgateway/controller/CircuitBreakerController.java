package com.smartllmgateway.controller;

import com.smartllmgateway.dto.CircuitBreakerStatusDto;
import com.smartllmgateway.statistics.StatisticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes live Resilience4j circuit breaker state and primary/backup routing metrics.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Circuit Breaker", description = "Inspect Resilience4j circuit breaker state and model failover metrics")
public class CircuitBreakerController {

    private final StatisticsService statisticsService;

    public CircuitBreakerController(StatisticsService statisticsService) {
        this.statisticsService = statisticsService;
    }

    @GetMapping("/circuit-breaker")
    @Operation(summary = "Get live circuit breaker state, failure rate, and primary/backup usage counts")
    public CircuitBreakerStatusDto getCircuitBreakerStatus() {
        return statisticsService.getCircuitBreakerStatus();
    }
}
