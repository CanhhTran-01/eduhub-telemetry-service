package com.eduhub.telemetry.dto;

public record AiUsageStatsResponse(
        Long totalRequests,
        Long successCount,
        Long errorCount,
        Long timeoutCount,
        Long cancelledCount,
        Long totalPromptTokens,
        Long totalCompletionTokens,
        Double averageTotalDurationMs,
        Double averageTokensPerSecond) {}
