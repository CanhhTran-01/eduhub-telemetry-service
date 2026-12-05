package com.telemetry.service;

import com.telemetry.entity.RawEvent;
import com.telemetry.event.TelemetryEventRequest;
import com.telemetry.exception.AppException;
import com.telemetry.exception.ErrorCode;
import com.telemetry.repository.RawEventRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class TelemetryEventIngestionService {
    private final RawEventRepository repository;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final RawEventUpdateStream updateStream;

    @Value("${telemetry.api-key}")
    private String expectedApiKey;

    public TelemetryEventIngestionService(
            RawEventRepository repository,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager,
            RawEventUpdateStream updateStream) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.updateStream = updateStream;
    }

    public void validateApiKey(String apiKey) {
        if (apiKey == null
                || !MessageDigest.isEqual(
                        expectedApiKey.getBytes(StandardCharsets.UTF_8), apiKey.getBytes(StandardCharsets.UTF_8))) {
            throw new AppException(ErrorCode.UNAUTHORIZED_API_KEY);
        }
    }

    public void ingest(TelemetryEventRequest request) {
        String eventId = request.eventId().toString();
        if (repository.existsById(eventId)) return;

        validatePayload(request.payload());

        try {
            RawEvent event = transactionTemplate.execute(status -> repository.saveAndFlush(RawEvent.builder()
                    .eventId(eventId)
                    .eventType(request.eventType())
                    .source(request.source())
                    .occurredAt(request.occurredAt())
                    .schemaVersion(request.schemaVersion())
                    .traceId(request.traceId())
                    .payload(request.payload())
                    .build()));
            updateStream.publishAfterCommit(event);
        } catch (DataIntegrityViolationException exception) {
            if (!repository.existsById(eventId)) throw exception;
        }
    }

    private void validatePayload(String payload) {
        try {
            JsonNode parsedPayload = objectMapper.readTree(payload);
            if (parsedPayload == null || !parsedPayload.isObject()) throw invalidPayload();
        } catch (JacksonException exception) {
            throw invalidPayload();
        }
    }

    private AppException invalidPayload() {
        return new AppException(
                ErrorCode.INVALID_REQUEST,
                List.of(new AppException.FieldError("payload", "Phải là một chuỗi JSON object hợp lệ")));
    }
}
