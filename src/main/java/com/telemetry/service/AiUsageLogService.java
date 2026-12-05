package com.telemetry.service;

import com.telemetry.dto.AiUsageBreakdownResponse;
import com.telemetry.dto.AiUsageGroupResponse;
import com.telemetry.dto.AiUsageLogResponse;
import com.telemetry.dto.AiUsageStatsResponse;
import com.telemetry.dto.AiUsageTrendResponse;
import com.telemetry.dto.PageResponse;
import com.telemetry.entity.AiUsageLog;
import com.telemetry.entity.AiUsageLog.Source;
import com.telemetry.entity.AiUsageLog.Status;
import com.telemetry.exception.AppException;
import com.telemetry.exception.ErrorCode;
import com.telemetry.repository.AiUsageLogRepository;
import com.telemetry.repository.AiUsageLogRepository.AiUsageGroupProjection;
import com.telemetry.repository.AiUsageLogRepository.AiUsageTrendProjection;
import com.telemetry.specification.AiUsageLogSpecification;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AiUsageLogService implements ApplicationRunner {
    private final AiUsageLogRepository repository;

    @Override
    public void run(@NonNull ApplicationArguments args) {
        repository.normalizeLegacyChatSources();
    }

    @Transactional
    public void record(AiUsageLog log) {
        repository.save(log);
    }

    @Transactional
    public void recordIfAbsent(AiUsageLog log) {
        if (!repository.existsByEventId(log.getEventId())) repository.save(log);
    }

    @Transactional(readOnly = true)
    public PageResponse<AiUsageLogResponse> search(
            Instant from,
            Instant to,
            String userId,
            String feature,
            String model,
            Source source,
            Status status,
            int page,
            int size) {
        validateRange(from, to);
        Page<AiUsageLog> results = repository.findAll(
                AiUsageLogSpecification.search(from, to, userId, feature, model, source, status),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "occurredAt")));
        return PageResponse.from(results.map(AiUsageLogResponse::from));
    }

    @Transactional(readOnly = true)
    public PageResponse<AiUsageLogResponse> errors(
            Instant from, Instant to, String userId, String feature, String model, Source source, int page, int size) {
        validateRange(from, to);
        Page<AiUsageLog> results = repository.findAll(
                AiUsageLogSpecification.errors(from, to, userId, feature, model, source),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "occurredAt")));
        return PageResponse.from(results.map(AiUsageLogResponse::from));
    }

    @Transactional(readOnly = true)
    public AiUsageStatsResponse summarize(
            Instant from, Instant to, String userId, String feature, String model, Source source, Status status) {
        validateRange(from, to);
        AiUsageLogRepository.AiUsageStatsProjection stats = repository.summarize(
                from, to, blankToNull(userId), blankToNull(feature), blankToNull(model), sourceName(source), status);
        return new AiUsageStatsResponse(
                stats.getTotalRequests(),
                stats.getSuccessCount(),
                stats.getErrorCount(),
                stats.getTimeoutCount(),
                stats.getCancelledCount(),
                stats.getTotalPromptTokens(),
                stats.getTotalCompletionTokens(),
                stats.getAverageTotalDurationMs(),
                stats.getAverageTokensPerSecond());
    }

    @Transactional(readOnly = true)
    public List<AiUsageTrendResponse> trends(
            Instant from,
            Instant to,
            String interval,
            String userId,
            String feature,
            String model,
            Source source,
            Status status) {
        validateRange(from, to);
        String normalizedInterval = interval == null ? "DAY" : interval.trim().toUpperCase();
        if (!List.of("HOUR", "DAY", "MONTH").contains(normalizedInterval)) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    List.of(new AppException.FieldError("interval", "Giá trị phải là HOUR, DAY hoặc MONTH")));
        }
        List<AiUsageTrendProjection> results =
                switch (normalizedInterval) {
                    case "HOUR" -> repository.trendsByHour(
                            from,
                            to,
                            blankToNull(userId),
                            blankToNull(feature),
                            blankToNull(model),
                            sourceName(source),
                            status);
                    case "DAY" -> repository.trendsByDay(
                            from,
                            to,
                            blankToNull(userId),
                            blankToNull(feature),
                            blankToNull(model),
                            sourceName(source),
                            status);
                    case "MONTH" -> repository.trendsByMonth(
                            from,
                            to,
                            blankToNull(userId),
                            blankToNull(feature),
                            blankToNull(model),
                            sourceName(source),
                            status);
                    default -> throw new IllegalStateException(
                            "Khoảng thời gian xu hướng đã kiểm tra không được hỗ trợ");
                };
        return results.stream().map(this::toTrend).toList();
    }

    @Transactional(readOnly = true)
    public AiUsageBreakdownResponse breakdown(
            Instant from, Instant to, String userId, String feature, String model, Source source, Status status) {
        validateRange(from, to);
        return new AiUsageBreakdownResponse(
                mapGroups(repository.byModel(
                        from,
                        to,
                        blankToNull(userId),
                        blankToNull(feature),
                        blankToNull(model),
                        sourceName(source),
                        status)),
                mapGroups(repository.byFeature(
                        from,
                        to,
                        blankToNull(userId),
                        blankToNull(feature),
                        blankToNull(model),
                        sourceName(source),
                        status)),
                mapGroups(repository.bySource(
                        from,
                        to,
                        blankToNull(userId),
                        blankToNull(feature),
                        blankToNull(model),
                        sourceName(source),
                        status)));
    }

    @Transactional(readOnly = true)
    public List<AiUsageGroupResponse> topUsers(
            Instant from,
            Instant to,
            String userId,
            String feature,
            String model,
            Source source,
            Status status,
            int limit) {
        validateRange(from, to);
        return mapGroups(repository.topUsers(
                from,
                to,
                blankToNull(userId),
                blankToNull(feature),
                blankToNull(model),
                sourceName(source),
                status,
                PageRequest.of(0, limit)));
    }

    @Transactional(readOnly = true)
    public List<AiUsageGroupResponse> topModels(
            Instant from,
            Instant to,
            String userId,
            String feature,
            String model,
            Source source,
            Status status,
            int limit) {
        validateRange(from, to);
        return mapGroups(repository.topModels(
                from,
                to,
                blankToNull(userId),
                blankToNull(feature),
                blankToNull(model),
                sourceName(source),
                status,
                PageRequest.of(0, limit)));
    }

    private List<AiUsageGroupResponse> mapGroups(List<AiUsageGroupProjection> groups) {
        return groups.stream()
                .map(group -> new AiUsageGroupResponse(
                        group.getKey(),
                        group.getRequestCount(),
                        group.getPromptTokens(),
                        group.getCompletionTokens(),
                        group.getAverageDurationMs()))
                .toList();
    }

    private AiUsageTrendResponse toTrend(AiUsageTrendProjection trend) {
        return new AiUsageTrendResponse(
                trend.getBucket(),
                trend.getRequestCount(),
                trend.getPromptTokens(),
                trend.getCompletionTokens(),
                trend.getAverageDurationMs());
    }

    private void validateRange(Instant from, Instant to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    java.util.List.of(
                            new AppException.FieldError("from", "Phải nhỏ hơn hoặc bằng thời điểm kết thúc")));
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String sourceName(Source source) {
        return source == null ? null : source.name();
    }
}
