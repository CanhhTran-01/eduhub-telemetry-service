package com.telemetry.processing;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class EventHandlerRegistry {
    private final Map<String, EventHandler> handlers;

    public EventHandlerRegistry(List<EventHandler> eventHandlers) {
        Map<String, EventHandler> registeredHandlers = new HashMap<>();
        for (EventHandler handler : eventHandlers) {
            String key = handler.getEventTypeAndSchemaVersion();
            EventHandler previous = registeredHandlers.putIfAbsent(key, handler);
            if (previous != null) throw new IllegalStateException("Duplicate event handler registered for " + key);
        }
        handlers = Map.copyOf(registeredHandlers);
    }

    public Optional<EventHandler> find(String eventTypeAndSchemaVersion) {
        return Optional.ofNullable(handlers.get(eventTypeAndSchemaVersion));
    }
}
