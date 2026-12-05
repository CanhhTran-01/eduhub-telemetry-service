package com.telemetry.dto;

public record RawEventStatsResponse(long total, long processed, long pending, long failed, long skipped) {}
