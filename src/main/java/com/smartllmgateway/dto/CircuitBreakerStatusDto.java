package com.smartllmgateway.dto;

public record CircuitBreakerStatusDto(
        String circuitBreakerName,
        String state,
        float failureRate,
        int numberOfBufferedCalls,
        int numberOfFailedCalls,
        int numberOfSuccessfulCalls,
        long numberOfNotPermittedCalls,
        float failureRateThreshold,
        int slidingWindowSize,
        int minimumNumberOfCalls,
        long waitDurationInOpenStateSeconds,
        int permittedNumberOfCallsInHalfOpenState,
        long primaryModelUsageCount,
        long backupModelUsageCount
) {
}
