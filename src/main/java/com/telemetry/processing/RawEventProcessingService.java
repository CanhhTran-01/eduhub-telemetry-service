package com.telemetry.processing;

import com.telemetry.entity.RawEvent;
import com.telemetry.entity.RawEvent.ProcessStatus;
import com.telemetry.repository.RawEventRepository;
import com.telemetry.service.RawEventUpdateStream;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RawEventProcessingService {
    private final RawEventRepository repository;
    private final EventHandlerRegistry handlerRegistry;
    private final RawEventProcessingProperties properties;
    private final RawEventUpdateStream updateStream;

    @Transactional
    public void process(String eventId) {
        RawEvent event = repository
                .findById(eventId)
                .orElseThrow(() -> new IllegalStateException("Raw event no longer exists: " + eventId));
        if (event.getProcessStatus() != ProcessStatus.PENDING) return;

        var handler = handlerRegistry.find(EventHandler.keyFor(event.getEventType(), event.getSchemaVersion()));
        if (handler.isEmpty()) {
            event.setProcessStatus(ProcessStatus.SKIPPED);
            event.setProcessedAt(Instant.now());
            event.setProcessError(null);
            updateStream.publishAfterCommit(event);
            return;
        }

        handler.get().handle(event);
        event.setProcessStatus(ProcessStatus.PROCESSED);
        event.setProcessedAt(Instant.now());
        event.setProcessError(null);
        event.setNextRetryAt(null);
        updateStream.publishAfterCommit(event);
    }

    @Transactional
    public void markInvalid(String eventId, String error) {
        updateFailedEvent(eventId, error);
    }

    @Transactional
    public void recordTransientFailure(String eventId, String error) {
        RawEvent event = repository
                .findById(eventId)
                .orElseThrow(() -> new IllegalStateException("Raw event no longer exists: " + eventId));
        if (event.getProcessStatus() != ProcessStatus.PENDING) return;

        int retryCount = event.getRetryCount() + 1;
        event.setRetryCount(retryCount);
        event.setProcessError(error);
        if (retryCount >= properties.maxRetries()) {
            event.setProcessStatus(ProcessStatus.FAILED);
            event.setProcessedAt(Instant.now());
            event.setNextRetryAt(null);
            updateStream.publishAfterCommit(event);
            return;
        }

        event.setNextRetryAt(Instant.now().plus(properties.retryDelay(retryCount)));
        updateStream.publishAfterCommit(event);
    }

    private void updateFailedEvent(String eventId, String error) {
        RawEvent event = repository
                .findById(eventId)
                .orElseThrow(() -> new IllegalStateException("Raw event no longer exists: " + eventId));
        if (event.getProcessStatus() != ProcessStatus.PENDING) {
            return;
        }
        event.setProcessStatus(ProcessStatus.FAILED);
        event.setProcessError(error);
        event.setProcessedAt(Instant.now());
        event.setNextRetryAt(null);
        updateStream.publishAfterCommit(event);
    }
}
