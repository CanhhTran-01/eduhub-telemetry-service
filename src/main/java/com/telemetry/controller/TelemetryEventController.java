package com.telemetry.controller;

import com.telemetry.dto.ApiResponse;
import com.telemetry.event.TelemetryEventRequest;
import com.telemetry.service.TelemetryEventIngestionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/telemetry/events")
@RequiredArgsConstructor
public class TelemetryEventController {
    private final TelemetryEventIngestionService telemetryEventIngestionService;

    @PostMapping
    public ResponseEntity<ApiResponse<Void>> ingest(
            @RequestHeader(name = "X-API-Key", required = false) String apiKey,
            @Valid @RequestBody TelemetryEventRequest body,
            HttpServletRequest request) {
        telemetryEventIngestionService.validateApiKey(apiKey);
        telemetryEventIngestionService.ingest(body);
        return ApiResponse.<Void>ok(null, request.getRequestURI()).toResponseEntity();
    }
}
