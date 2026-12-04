package com.eduhub.telemetry.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.eduhub.telemetry.dto.AiUsageBreakdownResponse;
import com.eduhub.telemetry.dto.AiUsageGroupResponse;
import com.eduhub.telemetry.dto.AiUsageStatsResponse;
import com.eduhub.telemetry.dto.AiUsageTrendResponse;
import com.eduhub.telemetry.dto.PageResponse;
import com.eduhub.telemetry.entity.AiUsageLog;
import com.eduhub.telemetry.entity.AiUsageLog.Source;
import com.eduhub.telemetry.entity.AiUsageLog.Status;
import com.eduhub.telemetry.repository.AiUsageLogRepository;
import com.eduhub.telemetry.service.AiUsageLogService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:ai_usage_test;DB_CLOSE_DELAY=-1")
class AiUsageLogServiceTests {
    @Autowired
    private AiUsageLogRepository repository;

    @Autowired
    private AiUsageLogService service;

    @BeforeEach
    void clearLogs() {
        repository.deleteAll();
    }

    @Test
    void searchesLogsAndAggregatesStatisticsUsingTheSameFilters() {
        Instant occurredAt = Instant.parse("2026-12-01T10:00:00Z");
        repository.save(log("event-success", "qwen3:8b", Status.SUCCESS, occurredAt, 10, 5, 800L, 6.25));
        repository.save(
                log("event-error", "qwen3:8b", Status.ERROR, occurredAt.plusSeconds(1), null, null, 100L, null));
        repository.save(
                log("event-other-model", "llama3", Status.SUCCESS, occurredAt.plusSeconds(2), 20, 10, 500L, 4.0));

        PageResponse<?> page =
                service.search(occurredAt, occurredAt.plusSeconds(1), null, null, "qwen3:8b", Source.SELF, null, 0, 10);
        AiUsageStatsResponse stats =
                service.summarize(occurredAt, occurredAt.plusSeconds(1), null, null, "qwen3:8b", null, null);

        assertEquals(2, page.totalElements());
        assertEquals(2L, stats.totalRequests());
        assertEquals(1L, stats.successCount());
        assertEquals(1L, stats.errorCount());
        assertEquals(10L, stats.totalPromptTokens());
        assertEquals(5L, stats.totalCompletionTokens());
        assertEquals(450.0, stats.averageTotalDurationMs());
        assertEquals(6.25, stats.averageTokensPerSecond());
    }

    @Test
    void providesTrendsBreakdownsTopListsAndErrorSearch() {
        Instant occurredAt = Instant.parse("2026-12-01T10:00:00Z");
        repository.save(log("event-success", "qwen3:8b", Status.SUCCESS, occurredAt, 10, 5, 800L, 6.25));
        repository.save(
                log("event-error", "qwen3:8b", Status.TIMEOUT, occurredAt.plusSeconds(1), null, null, 100L, null));
        repository.save(
                log("event-other-model", "llama3", Status.SUCCESS, occurredAt.plusSeconds(2), 20, 10, 500L, 4.0));

        List<AiUsageTrendResponse> trends =
                service.trends(occurredAt, occurredAt.plusSeconds(2), "DAY", null, null, null, null, null);
        AiUsageBreakdownResponse breakdown =
                service.breakdown(occurredAt, occurredAt.plusSeconds(2), null, null, null, null, null);
        List<AiUsageGroupResponse> topUsers =
                service.topUsers(occurredAt, occurredAt.plusSeconds(2), null, null, null, null, null, 10);
        List<AiUsageGroupResponse> topModels =
                service.topModels(occurredAt, occurredAt.plusSeconds(2), null, null, null, null, null, 10);
        PageResponse<?> errors = service.errors(occurredAt, occurredAt.plusSeconds(2), null, null, null, null, 0, 10);

        assertEquals(1, trends.size());
        assertNotNull(trends.getFirst().bucket());
        assertEquals(3L, trends.getFirst().requestCount());
        assertEquals(2, breakdown.models().size());
        assertEquals(1, breakdown.features().size());
        assertEquals(1, breakdown.sources().size());
        assertEquals("user-1", topUsers.getFirst().key());
        assertEquals(3L, topUsers.getFirst().requestCount());
        assertEquals("qwen3:8b", topModels.getFirst().key());
        assertEquals(1, errors.totalElements());
    }

    @Test
    void normalizesLegacyChatSourceToSelf() {
        Instant occurredAt = Instant.parse("2026-12-01T10:00:00Z");
        AiUsageLog legacyLog = log("event-legacy-source", "qwen3:8b", Status.SUCCESS, occurredAt, 10, 5, 800L, 6.25);
        legacyLog.setSource("CHAT");
        repository.saveAndFlush(legacyLog);

        assertEquals(1, repository.normalizeLegacyChatSources());
        assertEquals(Source.SELF.name(), repository.findAll().getFirst().getSource());
    }

    private AiUsageLog log(
            String eventId,
            String model,
            Status status,
            Instant occurredAt,
            Integer promptTokens,
            Integer completionTokens,
            Long durationMs,
            Double tokensPerSecond) {
        return AiUsageLog.builder()
                .eventId(eventId)
                .source(Source.SELF.name())
                .userId("user-1")
                .feature("chat")
                .model(model)
                .promptTokens(promptTokens)
                .completionTokens(completionTokens)
                .totalDurationMs(durationMs)
                .tokensPerSecond(tokensPerSecond)
                .status(status)
                .occurredAt(occurredAt)
                .build();
    }
}
