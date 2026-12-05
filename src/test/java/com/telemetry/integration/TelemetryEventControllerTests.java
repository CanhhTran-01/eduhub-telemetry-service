package com.telemetry.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.telemetry.entity.AiUsageLog;
import com.telemetry.entity.RawEvent;
import com.telemetry.event.TelemetryEventRequest;
import com.telemetry.processing.RawEventProcessor;
import com.telemetry.repository.AiUsageLogRepository;
import com.telemetry.repository.RawEventRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:h2:mem:telemetry_event_api_test;DB_CLOSE_DELAY=-1",
            "telemetry.api-key=test-api-key",
            "telemetry.processing.fixed-delay-ms=86400000"
        })
@AutoConfigureMockMvc
@Transactional
class TelemetryEventControllerTests {
    private static final String ENDPOINT = "/api/telemetry/events";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RawEventRepository rawEventRepository;

    @Autowired
    private AiUsageLogRepository aiUsageLogRepository;

    @Autowired
    private RawEventProcessor rawEventProcessor;

    @BeforeEach
    void clearEvents() {
        aiUsageLogRepository.deleteAll();
        rawEventRepository.deleteAll();
    }

    @Test
    void acceptsEnvelopeAndProcessesAiUsageIntoUsageLog() throws Exception {
        TelemetryEventRequest request = request(UUID.randomUUID());

        mockMvc.perform(post(ENDPOINT)
                        .header("X-API-Key", "test-api-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        RawEvent rawEvent =
                rawEventRepository.findById(request.eventId().toString()).orElseThrow();
        assertEquals(RawEvent.ProcessStatus.PENDING, rawEvent.getProcessStatus());
        rawEventProcessor.processPendingEvents();

        AiUsageLog usageLog = aiUsageLogRepository.findAll().getFirst();
        assertEquals(request.eventId().toString(), usageLog.getEventId());
        assertEquals("EDUHUB", usageLog.getSource());
        assertEquals("user-123", usageLog.getUserId());
        assertEquals("chat", usageLog.getFeature());
        assertEquals("qwen3:8b", usageLog.getModel());
        assertEquals(42, usageLog.getPromptTokens());
        assertEquals(AiUsageLog.Status.SUCCESS, usageLog.getStatus());
        assertTrue(
                rawEventRepository.findById(rawEvent.getEventId()).orElseThrow().getProcessStatus()
                        == RawEvent.ProcessStatus.PROCESSED);
    }

    @Test
    void acknowledgesDuplicateEventWithoutCreatingAnotherRawEvent() throws Exception {
        TelemetryEventRequest request = request(UUID.randomUUID());
        byte[] body = objectMapper.writeValueAsBytes(request);

        for (int attempt = 0; attempt < 2; attempt++) {
            mockMvc.perform(post(ENDPOINT)
                            .header("X-API-Key", "test-api-key")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("SUCCESS"));
        }

        assertEquals(1, rawEventRepository.count());
    }

    @Test
    void rejectsMissingOrInvalidApiKey() throws Exception {
        mockMvc.perform(post(ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request(UUID.randomUUID()))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("E002"));
    }

    @Test
    void rejectsPayloadThatIsNotValidJson() throws Exception {
        TelemetryEventRequest request =
                new TelemetryEventRequest(UUID.randomUUID(), "ai.usage", "eduhub", Instant.now(), 1, null, "{bad json");

        mockMvc.perform(post(ENDPOINT)
                        .header("X-API-Key", "test-api-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("E001"));

        assertEquals(0, rawEventRepository.count());
    }

    @Test
    void marksAiUsagePayloadMissingStatusAsFailedWithoutRetrying() throws Exception {
        TelemetryEventRequest request = new TelemetryEventRequest(
                UUID.randomUUID(), "ai.usage", "eduhub", Instant.now(), 1, null, "{\"model\":\"qwen3:8b\"}");
        mockMvc.perform(post(ENDPOINT)
                        .header("X-API-Key", "test-api-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isOk());

        rawEventProcessor.processPendingEvents();

        RawEvent event =
                rawEventRepository.findById(request.eventId().toString()).orElseThrow();
        assertEquals(RawEvent.ProcessStatus.FAILED, event.getProcessStatus());
        assertEquals(0, event.getRetryCount());
        assertTrue(aiUsageLogRepository.findAll().isEmpty());
    }

    @Test
    void listsAndFiltersEventsAndReturnsStatisticsAndDetail() throws Exception {
        RawEvent matching = saveRawEvent("eduhub", "ai.usage", 1, "trace-123", RawEvent.ProcessStatus.FAILED);
        saveRawEvent("notification", "notification.sent", 1, "trace-other", RawEvent.ProcessStatus.PENDING);

        mockMvc.perform(get(ENDPOINT)
                        .param("status", "FAILED")
                        .param("source", "eduhub")
                        .param("q", "trace-123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].eventId").value(matching.getEventId()))
                .andExpect(jsonPath("$.data.items[0].processStatus").value("FAILED"))
                .andExpect(jsonPath("$.data.items[0].processStatusLabel").value("Lỗi"));

        mockMvc.perform(get(ENDPOINT + "/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.failed").value(1))
                .andExpect(jsonPath("$.data.pending").value(1));

        mockMvc.perform(get(ENDPOINT + "/" + matching.getEventId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.event.eventId").value(matching.getEventId()))
                .andExpect(jsonPath("$.data.payload").value("{}"));

        mockMvc.perform(get(ENDPOINT + "/sources"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0]").value("eduhub"))
                .andExpect(jsonPath("$.data[1]").value("notification"));
    }

    @Test
    void retriesFailedEventAndRejectsRetryForOtherStatuses() throws Exception {
        RawEvent failed = saveRawEvent("eduhub", "ai.usage", 1, null, RawEvent.ProcessStatus.FAILED);
        failed.setRetryCount(3);
        failed.setProcessError("bad payload");
        failed.setProcessedAt(Instant.now());
        rawEventRepository.saveAndFlush(failed);
        RawEvent pending = saveRawEvent("eduhub", "ai.usage", 1, null, RawEvent.ProcessStatus.PENDING);

        mockMvc.perform(post(ENDPOINT + "/" + failed.getEventId() + "/retry"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.processStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.retryCount").value(0))
                .andExpect(jsonPath("$.data.processError").doesNotExist());

        RawEvent retried = rawEventRepository.findById(failed.getEventId()).orElseThrow();
        assertEquals(RawEvent.ProcessStatus.PENDING, retried.getProcessStatus());
        assertEquals(0, retried.getRetryCount());
        assertTrue(retried.getProcessError() == null);

        mockMvc.perform(post(ENDPOINT + "/" + pending.getEventId() + "/retry")).andExpect(status().isBadRequest());
    }

    @Test
    void exposesServerSentEventStream() throws Exception {
        mockMvc.perform(get(ENDPOINT + "/stream"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.request()
                        .asyncStarted());
    }

    private RawEvent saveRawEvent(
            String source, String eventType, int schemaVersion, String traceId, RawEvent.ProcessStatus status) {
        return rawEventRepository.saveAndFlush(RawEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .eventType(eventType)
                .source(source)
                .occurredAt(Instant.now())
                .schemaVersion(schemaVersion)
                .traceId(traceId)
                .payload("{}")
                .processStatus(status)
                .build());
    }

    private TelemetryEventRequest request(UUID eventId) {
        return new TelemetryEventRequest(
                eventId,
                "ai.usage",
                "eduhub",
                Instant.parse("2026-12-05T10:00:00Z"),
                1,
                "trace-123",
                """
                {
                  "userId": "user-123",
                  "feature": "chat",
                  "model": "qwen3:8b",
                  "promptTokens": 42,
                  "completionTokens": 18,
                  "totalDurationMs": 1500,
                  "evalDurationMs": 800,
                  "tokensPerSecond": 22.5,
                  "status": "SUCCESS",
                  "extra": {"think": true}
                }
                """);
    }
}
