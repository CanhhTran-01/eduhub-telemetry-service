package com.eduhub.telemetry.repository;

import com.eduhub.telemetry.entity.AiUsageLog;
import com.eduhub.telemetry.entity.AiUsageLog.Status;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface AiUsageLogRepository extends JpaRepository<AiUsageLog, Long>, JpaSpecificationExecutor<AiUsageLog> {
    @Modifying
    @Transactional
    @Query(value = "update ai_usage_logs set source = 'SELF' where source = 'CHAT'", nativeQuery = true)
    int normalizeLegacyChatSources();

    @Query(
            """
            select count(a) as totalRequests,
                   sum(case when a.status = com.eduhub.telemetry.entity.AiUsageLog.Status.SUCCESS then 1 else 0 end) as successCount,
                   sum(case when a.status = com.eduhub.telemetry.entity.AiUsageLog.Status.ERROR then 1 else 0 end) as errorCount,
                   sum(case when a.status = com.eduhub.telemetry.entity.AiUsageLog.Status.TIMEOUT then 1 else 0 end) as timeoutCount,
                   sum(case when a.status = com.eduhub.telemetry.entity.AiUsageLog.Status.CANCELLED then 1 else 0 end) as cancelledCount,
                   coalesce(sum(a.promptTokens), 0) as totalPromptTokens,
                   coalesce(sum(a.completionTokens), 0) as totalCompletionTokens,
                   avg(a.totalDurationMs) as averageTotalDurationMs,
                   avg(a.tokensPerSecond) as averageTokensPerSecond
            from AiUsageLog a
            where (:from is null or a.occurredAt >= :from)
              and (:to is null or a.occurredAt <= :to)
              and (:userId is null or a.userId = :userId)
              and (:feature is null or a.feature = :feature)
              and (:model is null or a.model = :model)
              and (:source is null or a.source = :source)
              and (:status is null or a.status = :status)
            """)
    AiUsageStatsProjection summarize(
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("userId") String userId,
            @Param("feature") String feature,
            @Param("model") String model,
            @Param("source") String source,
            @Param("status") Status status);

    @Query(
            """
            select function('date_trunc', 'HOUR', a.occurredAt) as bucket,
                   count(a) as requestCount,
                   coalesce(sum(a.promptTokens), 0) as promptTokens,
                   coalesce(sum(a.completionTokens), 0) as completionTokens,
                   avg(a.totalDurationMs) as averageDurationMs
            from AiUsageLog a
            where (:from is null or a.occurredAt >= :from)
              and (:to is null or a.occurredAt <= :to)
              and (:userId is null or a.userId = :userId)
              and (:feature is null or a.feature = :feature)
              and (:model is null or a.model = :model)
              and (:source is null or a.source = :source)
              and (:status is null or a.status = :status)
            group by function('date_trunc', 'HOUR', a.occurredAt)
            order by function('date_trunc', 'HOUR', a.occurredAt)
            """)
    List<AiUsageTrendProjection> trendsByHour(
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("userId") String userId,
            @Param("feature") String feature,
            @Param("model") String model,
            @Param("source") String source,
            @Param("status") Status status);

    @Query(
            """
            select function('date_trunc', 'DAY', a.occurredAt) as bucket,
                   count(a) as requestCount,
                   coalesce(sum(a.promptTokens), 0) as promptTokens,
                   coalesce(sum(a.completionTokens), 0) as completionTokens,
                   avg(a.totalDurationMs) as averageDurationMs
            from AiUsageLog a
            where (:from is null or a.occurredAt >= :from)
              and (:to is null or a.occurredAt <= :to)
              and (:userId is null or a.userId = :userId)
              and (:feature is null or a.feature = :feature)
              and (:model is null or a.model = :model)
              and (:source is null or a.source = :source)
              and (:status is null or a.status = :status)
            group by function('date_trunc', 'DAY', a.occurredAt)
            order by function('date_trunc', 'DAY', a.occurredAt)
            """)
    List<AiUsageTrendProjection> trendsByDay(
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("userId") String userId,
            @Param("feature") String feature,
            @Param("model") String model,
            @Param("source") String source,
            @Param("status") Status status);

    @Query(
            """
            select function('date_trunc', 'MONTH', a.occurredAt) as bucket,
                   count(a) as requestCount,
                   coalesce(sum(a.promptTokens), 0) as promptTokens,
                   coalesce(sum(a.completionTokens), 0) as completionTokens,
                   avg(a.totalDurationMs) as averageDurationMs
            from AiUsageLog a
            where (:from is null or a.occurredAt >= :from)
              and (:to is null or a.occurredAt <= :to)
              and (:userId is null or a.userId = :userId)
              and (:feature is null or a.feature = :feature)
              and (:model is null or a.model = :model)
              and (:source is null or a.source = :source)
              and (:status is null or a.status = :status)
            group by function('date_trunc', 'MONTH', a.occurredAt)
            order by function('date_trunc', 'MONTH', a.occurredAt)
            """)
    List<AiUsageTrendProjection> trendsByMonth(
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("userId") String userId,
            @Param("feature") String feature,
            @Param("model") String model,
            @Param("source") String source,
            @Param("status") Status status);

    @Query(
            """
            select a.model as key,
                   count(a) as requestCount,
                   coalesce(sum(a.promptTokens), 0) as promptTokens,
                   coalesce(sum(a.completionTokens), 0) as completionTokens,
                   avg(a.totalDurationMs) as averageDurationMs
            from AiUsageLog a
            where a.model is not null
              and (:from is null or a.occurredAt >= :from)
              and (:to is null or a.occurredAt <= :to)
              and (:userId is null or a.userId = :userId)
              and (:feature is null or a.feature = :feature)
              and (:model is null or a.model = :model)
              and (:source is null or a.source = :source)
              and (:status is null or a.status = :status)
            group by a.model
            order by a.model
            """)
    List<AiUsageGroupProjection> byModel(
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("userId") String userId,
            @Param("feature") String feature,
            @Param("model") String model,
            @Param("source") String source,
            @Param("status") Status status);

    @Query(
            """
            select a.feature as key,
                   count(a) as requestCount,
                   coalesce(sum(a.promptTokens), 0) as promptTokens,
                   coalesce(sum(a.completionTokens), 0) as completionTokens,
                   avg(a.totalDurationMs) as averageDurationMs
            from AiUsageLog a
            where a.feature is not null
              and (:from is null or a.occurredAt >= :from)
              and (:to is null or a.occurredAt <= :to)
              and (:userId is null or a.userId = :userId)
              and (:feature is null or a.feature = :feature)
              and (:model is null or a.model = :model)
              and (:source is null or a.source = :source)
              and (:status is null or a.status = :status)
            group by a.feature
            order by a.feature
            """)
    List<AiUsageGroupProjection> byFeature(
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("userId") String userId,
            @Param("feature") String feature,
            @Param("model") String model,
            @Param("source") String source,
            @Param("status") Status status);

    @Query(
            """
            select a.source as key,
                   count(a) as requestCount,
                   coalesce(sum(a.promptTokens), 0) as promptTokens,
                   coalesce(sum(a.completionTokens), 0) as completionTokens,
                   avg(a.totalDurationMs) as averageDurationMs
            from AiUsageLog a
            where a.source is not null
              and (:from is null or a.occurredAt >= :from)
              and (:to is null or a.occurredAt <= :to)
              and (:userId is null or a.userId = :userId)
              and (:feature is null or a.feature = :feature)
              and (:model is null or a.model = :model)
              and (:source is null or a.source = :source)
              and (:status is null or a.status = :status)
            group by a.source
            order by a.source
            """)
    List<AiUsageGroupProjection> bySource(
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("userId") String userId,
            @Param("feature") String feature,
            @Param("model") String model,
            @Param("source") String source,
            @Param("status") Status status);

    @Query(
            """
            select a.userId as key,
                   count(a) as requestCount,
                   coalesce(sum(a.promptTokens), 0) as promptTokens,
                   coalesce(sum(a.completionTokens), 0) as completionTokens,
                   avg(a.totalDurationMs) as averageDurationMs
            from AiUsageLog a
            where a.userId is not null
              and (:from is null or a.occurredAt >= :from)
              and (:to is null or a.occurredAt <= :to)
              and (:userId is null or a.userId = :userId)
              and (:feature is null or a.feature = :feature)
              and (:model is null or a.model = :model)
              and (:source is null or a.source = :source)
              and (:status is null or a.status = :status)
            group by a.userId
            order by count(a) desc
            """)
    List<AiUsageGroupProjection> topUsers(
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("userId") String userId,
            @Param("feature") String feature,
            @Param("model") String model,
            @Param("source") String source,
            @Param("status") Status status,
            Pageable pageable);

    @Query(
            """
            select a.model as key,
                   count(a) as requestCount,
                   coalesce(sum(a.promptTokens), 0) as promptTokens,
                   coalesce(sum(a.completionTokens), 0) as completionTokens,
                   avg(a.totalDurationMs) as averageDurationMs
            from AiUsageLog a
            where a.model is not null
              and (:from is null or a.occurredAt >= :from)
              and (:to is null or a.occurredAt <= :to)
              and (:userId is null or a.userId = :userId)
              and (:feature is null or a.feature = :feature)
              and (:model is null or a.model = :model)
              and (:source is null or a.source = :source)
              and (:status is null or a.status = :status)
            group by a.model
            order by count(a) desc
            """)
    List<AiUsageGroupProjection> topModels(
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("userId") String userId,
            @Param("feature") String feature,
            @Param("model") String model,
            @Param("source") String source,
            @Param("status") Status status,
            Pageable pageable);

    interface AiUsageTrendProjection {
        Instant getBucket();

        Long getRequestCount();

        Long getPromptTokens();

        Long getCompletionTokens();

        Double getAverageDurationMs();
    }

    interface AiUsageGroupProjection {
        String getKey();

        Long getRequestCount();

        Long getPromptTokens();

        Long getCompletionTokens();

        Double getAverageDurationMs();
    }

    interface AiUsageStatsProjection {
        Long getTotalRequests();

        Long getSuccessCount();

        Long getErrorCount();

        Long getTimeoutCount();

        Long getCancelledCount();

        Long getTotalPromptTokens();

        Long getTotalCompletionTokens();

        Double getAverageTotalDurationMs();

        Double getAverageTokensPerSecond();
    }
}
