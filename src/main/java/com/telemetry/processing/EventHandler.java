package com.telemetry.processing;

import com.telemetry.entity.RawEvent;

public interface EventHandler {

    void handle(RawEvent event);

    String getEventTypeAndSchemaVersion();

    static String keyFor(String eventType, int schemaVersion) {
        return eventType + ":" + schemaVersion;
    }
}
