package com.telemetry.processing;

public class EventPayloadException extends RuntimeException {
    public EventPayloadException(String message) {
        super(message);
    }

    public EventPayloadException(String message, Throwable cause) {
        super(message, cause);
    }
}
