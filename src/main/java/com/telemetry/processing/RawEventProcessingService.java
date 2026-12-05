package com.telemetry.processing;

import com.telemetry.entity.RawEvent;
import com.telemetry.entity.RawEvent.ProcessStatus;
import com.telemetry.repository.RawEventRepository;
import com.telemetry.service.RawEventUpdateStream;
import java.time.Instant;
import java.util.Optional;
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
        findPending(eventId).ifPresent(event -> {
            var handler = handlerRegistry.find(EventHandler.keyFor(event.getEventType(), event.getSchemaVersion()));
            if (handler.isEmpty()) {
                event.setProcessStatus(ProcessStatus.SKIPPED);
                event.setProcessedAt(Instant.now());
                event.setProcessError(null);
            } else {
                handler.get().handle(event);
                event.setProcessStatus(ProcessStatus.PROCESSED);
                event.setProcessedAt(Instant.now());
                event.setProcessError(null);
                event.setNextRetryAt(null);
            }
            updateStream.publishAfterCommit(event);
        });
    }

    @Transactional
    public void markInvalid(String eventId, String error) {
        findPending(eventId).ifPresent(event -> {
            markFailed(event, error);
            updateStream.publishAfterCommit(event);
        });
    }

    @Transactional
    public void recordTransientFailure(String eventId, String error) {
        findPending(eventId).ifPresent(event -> {
            int retryCount = event.getRetryCount() + 1;
            event.setRetryCount(retryCount);

            if (retryCount >= properties.maxRetries()) {
                markFailed(event, error);
            } else {
                event.setProcessError(error);
                event.setNextRetryAt(Instant.now().plus(properties.retryDelay(retryCount)));
            }
            updateStream.publishAfterCommit(event);
        });
    }

    private void markFailed(RawEvent event, String error) {
        event.setProcessStatus(ProcessStatus.FAILED);
        event.setProcessError(error);
        event.setProcessedAt(Instant.now());
        event.setNextRetryAt(null);
    }

    /** Trả về event nếu còn PENDING; ném exception nếu event không tồn tại. */
    private Optional<RawEvent> findPending(String eventId) {
        RawEvent event = repository
                .findById(eventId)
                .orElseThrow(() -> new IllegalStateException("Raw event no longer exists: " + eventId));
        return event.getProcessStatus() == ProcessStatus.PENDING ? Optional.of(event) : Optional.empty();
    }
}
