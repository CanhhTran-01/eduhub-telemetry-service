package com.telemetry.processing;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "telemetry.processing")
public record RawEventProcessingProperties(int batchSize, int maxRetries, List<Duration> retryDelays) {
    public RawEventProcessingProperties {
        validate(batchSize, maxRetries, retryDelays);
        retryDelays = List.copyOf(retryDelays);
    }

    public Duration retryDelay(int retryCount) {
        int index = Math.min(Math.max(retryCount, 1) - 1, retryDelays.size() - 1);
        return retryDelays.get(index);
    }

    private static void validate(int batchSize, int maxRetries, List<Duration> retryDelays) {
        if (batchSize < 1) throw new IllegalArgumentException("telemetry.processing.batch-size must be positive");
        if (maxRetries < 1) throw new IllegalArgumentException("telemetry.processing.max-retries must be positive");
        if (retryDelays == null
                || retryDelays.isEmpty()
                || retryDelays.stream().anyMatch(delay -> delay == null || delay.isNegative() || delay.isZero())) {
            throw new IllegalArgumentException("telemetry.processing.retry-delays must contain positive durations");
        }
    }
}
