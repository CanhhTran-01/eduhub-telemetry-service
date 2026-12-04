package com.eduhub.telemetry.dto;

public record AiUsageGroupResponse(
        String key, Long requestCount, Long promptTokens, Long completionTokens, Double averageDurationMs) {}
