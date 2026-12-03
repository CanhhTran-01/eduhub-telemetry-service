package com.eduhub.telemetry.dto;

public record ChatMetrics(
        Integer promptTokens,
        Integer completionTokens,
        Long totalDurationMs,
        Long evalDurationMs,
        Double tokensPerSecond) {}
