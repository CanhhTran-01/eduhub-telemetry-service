package com.eduhub.telemetry.config;

import java.net.http.HttpClient;
import java.time.Duration;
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
            int timeoutSeconds,
            int sseTimeoutSeconds) {}
}
