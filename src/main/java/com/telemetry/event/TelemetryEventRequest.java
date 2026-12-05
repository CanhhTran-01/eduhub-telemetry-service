package com.telemetry.event;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public record TelemetryEventRequest(
        @NotNull UUID eventId,
        @NotBlank @Size(max = 200) String eventType,
        @NotBlank @Size(max = 100) String source,
        @NotNull Instant occurredAt,
        @NotNull @Min(1) Integer schemaVersion,
        @Size(max = 100) String traceId,
        @NotBlank @Size(max = 1_048_576) String payload) {}
