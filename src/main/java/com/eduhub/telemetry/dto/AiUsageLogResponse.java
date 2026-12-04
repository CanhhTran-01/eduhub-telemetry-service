package com.eduhub.telemetry.dto;

import com.eduhub.telemetry.entity.AiUsageLog;
import java.time.Instant;

public record AiUsageLogResponse(
        Long id,
        String eventId,
        String source,
        String userId,
        String feature,
        String model,
        Integer promptTokens,
        Integer completionTokens,
        Long totalDurationMs,
        Long evalDurationMs,
        Double tokensPerSecond,
        AiUsageLog.Status status,
        String errorMessage,
        String extra,
        Instant occurredAt,
        Instant receivedAt) {

    public static AiUsageLogResponse from(AiUsageLog log) {
        return new AiUsageLogResponse(
                log.getId(),
                log.getEventId(),
                log.getSource(),
                log.getUserId(),
                log.getFeature(),
                log.getModel(),
                log.getPromptTokens(),
                log.getCompletionTokens(),
                log.getTotalDurationMs(),
                log.getEvalDurationMs(),
                log.getTokensPerSecond(),
                log.getStatus(),
                log.getErrorMessage(),
                log.getExtra(),
                log.getOccurredAt(),
                log.getReceivedAt());
    }
}
