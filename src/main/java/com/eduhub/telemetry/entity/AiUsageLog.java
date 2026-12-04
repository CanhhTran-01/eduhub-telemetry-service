package com.eduhub.telemetry.entity;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

@Entity
@Table(
        name = "ai_usage_logs",
        indexes = {
            @Index(name = "idx_ai_usage_log_occurred_at", columnList = "occurred_at"),
            @Index(name = "idx_ai_usage_log_user_id", columnList = "user_id"),
            @Index(name = "idx_ai_usage_log_model", columnList = "model"),
            @Index(name = "idx_ai_usage_log_feature", columnList = "feature")
        })
@Getter
@Setter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class AiUsageLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** UUID do bên gửi tạo, dùng để chống trùng lặp (ràng buộc duy nhất). */
    @Column(name = "event_id", nullable = false, unique = true, length = 64)
    private String eventId;

    @Column(name = "source", nullable = false, length = 20)
    private String source;

    @Column(name = "user_id", length = 100)
    private String userId;

    @Column(name = "feature", length = 100)
    private String feature;

    @Column(name = "model", length = 100)
    private String model;

    @Column(name = "prompt_tokens")
    private Integer promptTokens;

    @Column(name = "completion_tokens")
    private Integer completionTokens;

    @Column(name = "total_duration_ms")
    private Long totalDurationMs;

    @Column(name = "eval_duration_ms")
    private Long evalDurationMs;

    @Column(name = "tokens_per_second")
    private Double tokensPerSecond;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private Status status;

    /** Mã lỗi hoặc nội dung mô tả ngắn an toàn, không chứa prompt/response. */
    @Column(name = "error_message", length = 500)
    private String errorMessage;

    /** Chuỗi JSON tùy chọn chứa thông tin bổ sung, ví dụ {"think": true}. */
    @Lob
    @Column(name = "extra")
    private String extra;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @PrePersist
    void onCreate() {
        if (receivedAt == null) receivedAt = Instant.now();
        if ("SELF".equals(source) && (userId == null || userId.isBlank())) userId = "CT080107";
    }

    @AllArgsConstructor
    @Getter
    public enum Status {
        SUCCESS("Thành công"),
        ERROR("Lỗi"),
        TIMEOUT("Hết thời gian chờ"),
        CANCELLED("Đã hủy");
        private final String label;
    }

    @AllArgsConstructor
    @Getter
    public enum Source {
        EDUHUB("EduGPT"),
        SELF("LocalGPT");
        private final String label;
    }
}
