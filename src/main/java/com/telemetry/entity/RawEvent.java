package com.telemetry.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.*;

@Entity
@Table(
        name = "raw_events",
        indexes = {@Index(name = "idx_raw_events_processing", columnList = "process_status, next_retry_at, occurred_at")
        })
@Getter
@Setter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class RawEvent {
    @Id
    @Column(name = "event_id", nullable = false, unique = true, length = 64)
    private String eventId;

    @Column(name = "event_type", nullable = false, length = 200)
    private String eventType;

    @Column(name = "source", nullable = false, length = 100)
    private String source;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "schema_version", nullable = false)
    private Integer schemaVersion;

    @Column(name = "trace_id", length = 100)
    private String traceId;

    @Column(name = "payload", nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "process_status", nullable = false, length = 20)
    @Builder.Default
    private ProcessStatus processStatus = ProcessStatus.PENDING;

    @Column(name = "process_error", columnDefinition = "TEXT")
    private String processError;

    @Column(name = "processed_at")
    private Instant processedAt;

    @Column(name = "retry_count", nullable = false)
    @Builder.Default
    private int retryCount = 0;

    @Column(name = "next_retry_at")
    private Instant nextRetryAt;

    @PrePersist
    void onCreate() {
        if (receivedAt == null) receivedAt = Instant.now();
        if (processStatus == null) processStatus = ProcessStatus.PENDING;
    }

    @Getter
    @RequiredArgsConstructor
    public enum ProcessStatus {
        PENDING("Chờ xử lý"),
        PROCESSED("Đã xử lý"),
        FAILED("Lỗi"),
        SKIPPED("Bỏ qua");

        private final String label;
    }
}
