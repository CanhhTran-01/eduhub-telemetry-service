package com.telemetry.processing;

import com.telemetry.entity.RawEvent;
import com.telemetry.entity.RawEvent.ProcessStatus;
import com.telemetry.repository.RawEventRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class RawEventProcessor {
    private final RawEventRepository repository;
    private final RawEventProcessingService processingService;
    private final RawEventProcessingProperties properties;

    @Scheduled(fixedDelayString = "${telemetry.processing.fixed-delay-ms:5000}")
    public void processPendingEvents() {
        var events = repository.findReadyForProcessing(
                ProcessStatus.PENDING, Instant.now(), PageRequest.of(0, properties.batchSize()));
        for (RawEvent event : events) {
            processEvent(event);
        }
    }

    private void processEvent(RawEvent event) {
        try {
            processingService.process(event.getEventId());
        } catch (EventPayloadException exception) {
            try {
                processingService.markInvalid(event.getEventId(), errorMessage(exception));
            } catch (RuntimeException statusException) {
                log.error("Failed to mark invalid raw event {}", event.getEventId(), statusException);
            }
        } catch (RuntimeException exception) {
            try {
                processingService.recordTransientFailure(event.getEventId(), errorMessage(exception));
            } catch (RuntimeException retryException) {
                log.error("Failed to record processing failure for raw event {}", event.getEventId(), retryException);
            }
            log.warn("Failed to process raw event {}", event.getEventId(), exception);
        }
    }

    private String errorMessage(RuntimeException exception) {
        String message = exception.getMessage();
        String error = message == null || message.isBlank()
                ? exception.getClass().getSimpleName()
                : exception.getClass().getSimpleName() + ": " + message;
        return error.length() <= 2000 ? error : error.substring(0, 2000);
    }
}
