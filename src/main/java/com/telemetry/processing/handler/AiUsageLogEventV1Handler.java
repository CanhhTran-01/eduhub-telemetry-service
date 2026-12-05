package com.telemetry.processing.handler;

import com.telemetry.entity.AiUsageLog;
import com.telemetry.entity.RawEvent;
import com.telemetry.processing.EventHandler;
import com.telemetry.processing.EventPayloadException;
import com.telemetry.service.AiUsageLogService;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class AiUsageLogEventV1Handler implements EventHandler {
    public static final String EVENT_TYPE = "ai.usage";
    public static final int SCHEMA_VERSION = 1;

    private final ObjectMapper objectMapper;
    private final AiUsageLogService aiUsageLogService;

    @Override
    public String getEventTypeAndSchemaVersion() {
        return EventHandler.keyFor(EVENT_TYPE, SCHEMA_VERSION);
    }

    @Override
    public void handle(RawEvent event) {
        AiUsagePayload payload;
        try {
            payload = objectMapper
                    .readerFor(AiUsagePayload.class)
                    .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(event.getPayload());
        } catch (JacksonException exception) {
            throw new EventPayloadException("Payload does not match ai.usage schema version 1");
        }

        validate(event, payload);

        JsonNode extra = payload.extra();
        aiUsageLogService.recordIfAbsent(AiUsageLog.builder()
                .eventId(event.getEventId())
                .source(parseSource(event.getSource()).name())
                .userId(payload.userId())
                .feature(payload.feature())
                .model(payload.model())
                .promptTokens(payload.promptTokens())
                .completionTokens(payload.completionTokens())
                .totalDurationMs(payload.totalDurationMs())
                .evalDurationMs(payload.evalDurationMs())
                .tokensPerSecond(payload.tokensPerSecond())
                .status(payload.status())
                .errorMessage(payload.errorMessage())
                .extra(extra == null ? null : extra.toString())
                .occurredAt(event.getOccurredAt())
                .build());
    }

    private void validate(RawEvent event, AiUsagePayload payload) {
        parseSource(event.getSource());
        if (payload.status() == null) {
            throw new EventPayloadException("ai.usage payload requires status");
        }
        checkLength("userId", payload.userId(), 100);
        checkLength("feature", payload.feature(), 100);
        checkLength("model", payload.model(), 100);
        checkLength("errorMessage", payload.errorMessage(), 500);
        if (negative(payload.promptTokens())
                || negative(payload.completionTokens())
                || negative(payload.totalDurationMs())
                || negative(payload.evalDurationMs())
                || payload.tokensPerSecond() != null
                        && (!Double.isFinite(payload.tokensPerSecond()) || payload.tokensPerSecond() < 0)) {
            throw new EventPayloadException("ai.usage payload contains a negative or invalid metric");
        }
    }

    private AiUsageLog.Source parseSource(String source) {
        try {
            return AiUsageLog.Source.valueOf(source.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new EventPayloadException("ai.usage source must be EDUHUB or SELF");
        }
    }

    private void checkLength(String field, String value, int maxLength) {
        if (value != null && value.length() > maxLength) {
            throw new EventPayloadException("ai.usage " + field + " exceeds its maximum length");
        }
    }

    private boolean negative(Number number) {
        return number != null && number.longValue() < 0;
    }

    private record AiUsagePayload(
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
            JsonNode extra) {}
}
