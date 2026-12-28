package com.smartllmgateway.dto;

import java.time.Instant;
import java.util.Map;

public record HealthStatusDto(
        String status,
        Instant timestamp,
        boolean postgresAvailable,
        boolean pgvectorEnabled,
        boolean redisAvailable,
        String circuitBreakerState,
        String primaryProvider,
        String backupProvider,
        Map<String, String> details
) {
}
