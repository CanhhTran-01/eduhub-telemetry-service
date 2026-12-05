package com.telemetry.controller;

import com.telemetry.dto.ApiResponse;
import com.telemetry.dto.PageResponse;
import com.telemetry.dto.RawEventDetailResponse;
import com.telemetry.dto.RawEventResponse;
import com.telemetry.dto.RawEventStatsResponse;
import com.telemetry.entity.RawEvent.ProcessStatus;
import com.telemetry.service.RawEventQueryService;
import com.telemetry.service.RawEventUpdateStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/telemetry/events")
@RequiredArgsConstructor
@Validated
public class RawEventController {
    private final RawEventQueryService queryService;
    private final RawEventUpdateStream updateStream;

    @GetMapping("/stream")
    public SseEmitter stream() {
        return updateStream.subscribe();
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<RawEventResponse>>> search(
            @RequestParam(required = false) ProcessStatus status,
            @RequestParam(required = false) String source,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size,
            HttpServletRequest request) {
        return ApiResponse.ok(queryService.search(status, source, q, page, size), request.getRequestURI())
                .toResponseEntity();
    }

    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<RawEventStatsResponse>> stats(HttpServletRequest request) {
        return ApiResponse.ok(queryService.stats(), request.getRequestURI()).toResponseEntity();
    }

    @GetMapping("/sources")
    public ResponseEntity<ApiResponse<List<String>>> sources(HttpServletRequest request) {
        return ApiResponse.ok(queryService.sources(), request.getRequestURI()).toResponseEntity();
    }

    @GetMapping("/{eventId}")
    public ResponseEntity<ApiResponse<RawEventDetailResponse>> get(
            @PathVariable String eventId, HttpServletRequest request) {
        return ApiResponse.ok(queryService.get(eventId), request.getRequestURI())
                .toResponseEntity();
    }

    @PostMapping("/{eventId}/retry")
    public ResponseEntity<ApiResponse<RawEventResponse>> retry(
            @PathVariable String eventId, HttpServletRequest request) {
        return ApiResponse.ok(queryService.retry(eventId), request.getRequestURI())
                .toResponseEntity();
    }
}
