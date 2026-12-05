package com.telemetry.dto;

import com.telemetry.entity.RawEvent;
import com.telemetry.entity.RawEvent.ProcessStatus;
import java.time.Instant;

public record RawEventResponse(
        String eventId,
        String eventType,
        String source,
        Instant occurredAt,
        Integer schemaVersion,
        String traceId,
        Instant receivedAt,
        ProcessStatus processStatus,
        String processStatusLabel,
        String processError,
        Instant processedAt,
        int retryCount) {
    public static RawEventResponse from(RawEvent event) {
        return new RawEventResponse(
                event.getEventId(),
                event.getEventType(),
                event.getSource(),
                event.getOccurredAt(),
                event.getSchemaVersion(),
                event.getTraceId(),
                event.getReceivedAt(),
                event.getProcessStatus(),
                event.getProcessStatus().getLabel(),
                event.getProcessError(),
                event.getProcessedAt(),
                event.getRetryCount());
    }
}
