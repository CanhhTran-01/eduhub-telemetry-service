package com.telemetry.service;

import com.telemetry.dto.RawEventResponse;
import com.telemetry.entity.RawEvent;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
@Slf4j
public class RawEventUpdateStream {
    private final Set<SseEmitter> emitters = ConcurrentHashMap.newKeySet();

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(0L);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(error -> emitters.remove(emitter));
        return emitter;
    }

    public void publishAfterCommit(RawEvent event) {
        RawEventResponse response = RawEventResponse.from(event);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publish(response);
                }
            });
        } else {
            publish(response);
        }
    }

    private void publish(RawEventResponse event) {
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name("raw-event").data(event));
            } catch (IOException | IllegalStateException exception) {
                emitters.remove(emitter);
                emitter.completeWithError(exception);
                log.debug("Removed disconnected raw event SSE client");
            }
        }
    }
}
