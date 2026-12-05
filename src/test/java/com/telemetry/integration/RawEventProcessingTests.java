package com.telemetry.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.telemetry.entity.RawEvent;
import com.telemetry.entity.RawEvent.ProcessStatus;
import com.telemetry.processing.EventHandler;
import com.telemetry.processing.EventHandlerRegistry;
import com.telemetry.processing.EventPayloadException;
import com.telemetry.processing.RawEventProcessingProperties;
import com.telemetry.processing.RawEventProcessingService;
import com.telemetry.repository.RawEventRepository;
import com.telemetry.service.RawEventUpdateStream;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:h2:mem:raw_event_processing_test;DB_CLOSE_DELAY=-1",
            "telemetry.processing.fixed-delay-ms=86400000"
        })
@Transactional
class RawEventProcessingTests {
    @Autowired
    private RawEventRepository repository;

    @Autowired
    private RawEventUpdateStream updateStream;

    @Test
    void selectsOnlyDuePendingEventsInOccurredAtOrder() {
        Instant now = Instant.now();
        RawEvent later = saveEvent("user.login", 1);
        later.setOccurredAt(now.plusSeconds(1));
        RawEvent earlier = saveEvent("user.login", 1);
        earlier.setOccurredAt(now);
        RawEvent deferred = saveEvent("user.login", 1);
        deferred.setNextRetryAt(now.plusSeconds(60));
        repository.flush();

        List<RawEvent> ready = repository.findReadyForProcessing(ProcessStatus.PENDING, now, PageRequest.of(0, 10));

        assertEquals(
                List.of(earlier.getEventId(), later.getEventId()),
                ready.stream().map(RawEvent::getEventId).toList());
    }

    @Test
    void processesEventUsingHandlerForEventTypeAndSchemaVersion() {
        RawEvent event = saveEvent("user.login", 1);
        EventHandler handler = handler("user.login", 1, ignored -> {});
        RawEventProcessingService service = service(handler);

        service.process(event.getEventId());

        assertEquals(
                ProcessStatus.PROCESSED,
                repository.findById(event.getEventId()).orElseThrow().getProcessStatus());
    }

    @Test
    void skipsEventWhenNoHandlerMatchesItsEventTypeAndVersion() {
        RawEvent event = saveEvent("user.login", 2);
        RawEventProcessingService service = service(handler("user.login", 1, ignored -> {}));

        service.process(event.getEventId());

        RawEvent processed = repository.findById(event.getEventId()).orElseThrow();
        assertEquals(ProcessStatus.SKIPPED, processed.getProcessStatus());
        assertEquals(0, processed.getRetryCount());
    }

    @Test
    void recordsTransientFailuresWithBackoffAndFailsAfterRetryLimit() {
        RawEvent event = saveEvent("user.login", 1);
        RawEventProcessingService service = service(handler("user.login", 1, ignored -> {}));

        Instant beforeFailure = Instant.now();
        service.recordTransientFailure(event.getEventId(), "temporary failure");

        RawEvent pending = repository.findById(event.getEventId()).orElseThrow();
        assertEquals(ProcessStatus.PENDING, pending.getProcessStatus());
        assertEquals(1, pending.getRetryCount());
        assertTrue(pending.getNextRetryAt().compareTo(beforeFailure.plusSeconds(5)) >= 0);
        assertTrue(pending.getNextRetryAt().compareTo(Instant.now().plusSeconds(5)) <= 0);

        for (int attempt = 2; attempt <= 5; attempt++) {
            service.recordTransientFailure(event.getEventId(), "temporary failure");
        }

        RawEvent failed = repository.findById(event.getEventId()).orElseThrow();
        assertEquals(ProcessStatus.FAILED, failed.getProcessStatus());
        assertEquals(5, failed.getRetryCount());
        assertEquals("temporary failure", failed.getProcessError());
    }

    @Test
    void invalidPayloadExceptionCanBeMarkedAsPermanentFailure() {
        RawEvent event = saveEvent("user.login", 1);
        EventHandler handler = handler("user.login", 1, ignored -> {
            throw new EventPayloadException("invalid payload");
        });
        RawEventProcessingService service = service(handler);

        assertThrows(EventPayloadException.class, () -> service.process(event.getEventId()));
        service.markInvalid(event.getEventId(), "invalid payload");

        RawEvent failed = repository.findById(event.getEventId()).orElseThrow();
        assertEquals(ProcessStatus.FAILED, failed.getProcessStatus());
        assertEquals(0, failed.getRetryCount());
    }

    private RawEvent saveEvent(String eventType, int schemaVersion) {
        return repository.saveAndFlush(RawEvent.builder()
                .eventId("event-" + java.util.UUID.randomUUID())
                .eventType(eventType)
                .source("test")
                .occurredAt(Instant.now())
                .schemaVersion(schemaVersion)
                .payload("{}")
                .build());
    }

    private RawEventProcessingService service(EventHandler handler) {
        return new RawEventProcessingService(
                repository,
                new EventHandlerRegistry(List.of(handler)),
                new RawEventProcessingProperties(
                        100,
                        5,
                        List.of(
                                Duration.ofSeconds(5),
                                Duration.ofSeconds(30),
                                Duration.ofMinutes(2),
                                Duration.ofMinutes(10))),
                updateStream);
    }

    private EventHandler handler(String eventType, int schemaVersion, java.util.function.Consumer<RawEvent> action) {
        return new EventHandler() {
            @Override
            public String getEventTypeAndSchemaVersion() {
                return EventHandler.keyFor(eventType, schemaVersion);
            }

            @Override
            public void handle(RawEvent event) {
                action.accept(event);
            }
        };
    }
}
