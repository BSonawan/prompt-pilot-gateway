package com.smartllmgateway.controller;

import com.smartllmgateway.dto.CacheStatsDto;
import com.smartllmgateway.dto.GatewayStatsDto;
import com.smartllmgateway.dto.RedisStatsDto;
import com.smartllmgateway.dto.TokenStatsDto;
import com.smartllmgateway.statistics.StatisticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dashboard-ready monitoring endpoints for overall gateway, token, cache, and Redis metrics.
 */
@RestController
@RequestMapping("/api/v1/stats")
@Tag(name = "Gateway Statistics", description = "Monitoring endpoints for requests, tokens, cache hits, and Redis status")
public class StatsController {

    private final StatisticsService statisticsService;

    public StatsController(StatisticsService statisticsService) {
        this.statisticsService = statisticsService;
    }

    @GetMapping
    @Operation(summary = "Get overall gateway statistics")
    public GatewayStatsDto getOverallStats() {
        return statisticsService.getGatewayStats();
    }

    @GetMapping("/tokens")
    @Operation(summary = "Get detailed token optimization and cost statistics")
    public TokenStatsDto getTokenStats() {
        return statisticsService.getTokenStats();
    }

    @GetMapping("/cache")
    @Operation(summary = "Get exact and semantic cache hit/miss statistics")
    public CacheStatsDto getCacheStats() {
        return statisticsService.getCacheStats();
    }

    @GetMapping("/redis")
    @Operation(summary = "Get Redis availability and in-memory fallback usage status")
    public RedisStatsDto getRedisStats() {
        return statisticsService.getRedisStats();
    }
}
