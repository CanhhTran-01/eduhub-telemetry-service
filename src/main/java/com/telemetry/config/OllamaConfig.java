package com.telemetry.config;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(OllamaConfig.OllamaProperties.class)
public class OllamaConfig {
    @Bean
    RestClient ollamaRestClient(OllamaProperties props) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1) // tránh h2c khi giao tiếp với ollama
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(props.timeoutSeconds()));
        return RestClient.builder()
                .baseUrl(props.baseUrl())
                .requestFactory(factory)
                .build();
    }

    @ConfigurationProperties(prefix = "ollama")
    public record OllamaProperties(
            String baseUrl,
            String defaultModel,
            boolean thinkDefault,
            List<String> excludedModels,
            int timeoutSeconds,
            int sseTimeoutSeconds) {

        public boolean isModelExcluded(String model) {
            if (model == null || excludedModels == null) return false;
            String normalizedModel = normalizeModelName(model);
            return excludedModels.stream()
                    .filter(excluded -> excluded != null && !excluded.isBlank())
                    .map(OllamaProperties::normalizeModelName)
                    .anyMatch(normalizedModel::equals);
        }

        private static String normalizeModelName(String model) {
            String normalized = model.trim().toLowerCase(Locale.ROOT);
            return normalized.endsWith(":latest")
                    ? normalized.substring(0, normalized.length() - ":latest".length())
                    : normalized;
        }
    }
}
