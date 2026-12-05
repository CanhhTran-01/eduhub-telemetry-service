package com.telemetry.dto;

import com.telemetry.entity.RawEvent;

public record RawEventDetailResponse(RawEventResponse event, String payload) {
    public static RawEventDetailResponse from(RawEvent event) {
        return new RawEventDetailResponse(RawEventResponse.from(event), event.getPayload());
    }
}
