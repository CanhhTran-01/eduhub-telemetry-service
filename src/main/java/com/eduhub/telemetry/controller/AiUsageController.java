package com.eduhub.telemetry.controller;

import com.eduhub.telemetry.dto.AiUsageBreakdownResponse;
import com.eduhub.telemetry.dto.AiUsageGroupResponse;
import com.eduhub.telemetry.dto.AiUsageLogResponse;
import com.eduhub.telemetry.dto.AiUsageStatsResponse;
import com.eduhub.telemetry.dto.AiUsageTrendResponse;
import com.eduhub.telemetry.dto.ApiResponse;
import com.eduhub.telemetry.dto.PageResponse;
import com.eduhub.telemetry.entity.AiUsageLog.Status;
import com.eduhub.telemetry.entity.AiUsageLog.Source;
import com.eduhub.telemetry.service.AiUsageLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/ai-usage-logs", "/api/ai-usage"})
@RequiredArgsConstructor
@Validated
public class AiUsageController {
    private final AiUsageLogService aiUsageLogService;

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<AiUsageLogResponse>>> search(
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) String feature,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) Source source,
            @RequestParam(required = false) Status status,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "Trang phải lớn hơn hoặc bằng 0") int page,
            @RequestParam(defaultValue = "50")
                    @Min(value = 1, message = "Kích thước trang phải từ 1 đến 200")
                    @Max(value = 200, message = "Kích thước trang phải từ 1 đến 200")
                    int size,
            HttpServletRequest request) {
        return ApiResponse.ok(
                        aiUsageLogService.search(from, to, userId, feature, model, source, status, page, size),
                        request.getRequestURI())
                .toResponseEntity();
    }

    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<AiUsageStatsResponse>> stats(
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) String feature,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) Source source,
            @RequestParam(required = false) Status status,
            HttpServletRequest request) {
        return ApiResponse.ok(
                        aiUsageLogService.summarize(from, to, userId, feature, model, source, status),
                        request.getRequestURI())
                .toResponseEntity();
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<AiUsageStatsResponse>> summary(
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) String feature,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) Source source,
            @RequestParam(required = false) Status status,
            HttpServletRequest request) {
        return ApiResponse.ok(
                        aiUsageLogService.summarize(from, to, userId, feature, model, source, status),
                        request.getRequestURI())
                .toResponseEntity();
    }

    @GetMapping("/trends")
    public ResponseEntity<ApiResponse<List<AiUsageTrendResponse>>> trends(
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "DAY") String interval,
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) String feature,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) Source source,
            @RequestParam(required = false) Status status,
            HttpServletRequest request) {
        return ApiResponse.ok(
                        aiUsageLogService.trends(from, to, interval, userId, feature, model, source, status),
                        request.getRequestURI())
                .toResponseEntity();
    }

    @GetMapping("/breakdown")
    public ResponseEntity<ApiResponse<AiUsageBreakdownResponse>> breakdown(
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) String feature,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) Source source,
            @RequestParam(required = false) Status status,
            HttpServletRequest request) {
        return ApiResponse.ok(
                        aiUsageLogService.breakdown(from, to, userId, feature, model, source, status),
                        request.getRequestURI())
                .toResponseEntity();
    }

    @GetMapping("/top-users")
    public ResponseEntity<ApiResponse<List<AiUsageGroupResponse>>> topUsers(
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) String feature,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) Source source,
            @RequestParam(required = false) Status status,
            @RequestParam(defaultValue = "10")
                    @Min(value = 1, message = "Giới hạn phải từ 1 đến 100")
                    @Max(value = 100, message = "Giới hạn phải từ 1 đến 100")
                    int limit,
            HttpServletRequest request) {
        return ApiResponse.ok(
                        aiUsageLogService.topUsers(from, to, userId, feature, model, source, status, limit),
                        request.getRequestURI())
                .toResponseEntity();
    }

    @GetMapping("/top-models")
    public ResponseEntity<ApiResponse<List<AiUsageGroupResponse>>> topModels(
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) String feature,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) Source source,
            @RequestParam(required = false) Status status,
            @RequestParam(defaultValue = "10")
                    @Min(value = 1, message = "Giới hạn phải từ 1 đến 100")
                    @Max(value = 100, message = "Giới hạn phải từ 1 đến 100")
                    int limit,
            HttpServletRequest request) {
        return ApiResponse.ok(
                        aiUsageLogService.topModels(from, to, userId, feature, model, source, status, limit),
                        request.getRequestURI())
                .toResponseEntity();
    }

    @GetMapping("/errors")
    public ResponseEntity<ApiResponse<PageResponse<AiUsageLogResponse>>> errors(
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) String userId,
            @RequestParam(required = false) String feature,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) Source source,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "Trang phải lớn hơn hoặc bằng 0") int page,
            @RequestParam(defaultValue = "50")
                    @Min(value = 1, message = "Kích thước trang phải từ 1 đến 200")
                    @Max(value = 200, message = "Kích thước trang phải từ 1 đến 200")
                    int size,
            HttpServletRequest request) {
        return ApiResponse.ok(
                        aiUsageLogService.errors(from, to, userId, feature, model, source, page, size),
                        request.getRequestURI())
                .toResponseEntity();
    }
}
