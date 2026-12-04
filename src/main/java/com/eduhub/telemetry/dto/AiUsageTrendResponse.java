package com.eduhub.telemetry.dto;

import java.time.Instant;

public record AiUsageTrendResponse(
        Instant bucket, Long requestCount, Long promptTokens, Long completionTokens, Double averageDurationMs) {}
