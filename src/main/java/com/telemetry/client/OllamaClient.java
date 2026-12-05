package com.telemetry.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.telemetry.config.OllamaConfig;
import com.telemetry.dto.ChatMetrics;
import com.telemetry.exception.AppException;
import com.telemetry.exception.ErrorCode;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.SocketTimeoutException;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Component
@Slf4j
@RequiredArgsConstructor
public class OllamaClient {
    private final RestClient ollamaRestClient;
    private final JsonMapper jsonMapper;
    private final OllamaConfig.OllamaProperties props;

    public interface StreamListener {
        void onThinking(String text);

        void onContent(String text);

        void onDone(ChatMetrics metrics);

        boolean isActive();
    }

    public record Message(String role, String content) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Tags(List<ModelInfo> models) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ModelInfo(String name) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Chunk(
            String error,
            ChunkMessage message,
            boolean done,
            @JsonProperty("prompt_eval_count") Integer promptEvalCount,
            @JsonProperty("eval_count") Integer evalCount,
            @JsonProperty("total_duration") Long totalDuration,
            @JsonProperty("eval_duration") Long evalDuration) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        public record ChunkMessage(String content, String thinking) {}
    }

    public List<String> listModels() {
        try {
            return ollamaRestClient.get().uri("/api/tags").exchange((request, response) -> {
                if (response.getStatusCode().isError()) throw new AppException(ErrorCode.OLLAMA_ERROR);
                Tags tags = jsonMapper.readValue(response.getBody(), Tags.class);
                if (tags == null || tags.models() == null) {
                    throw new AppException(ErrorCode.OLLAMA_ERROR, "Danh sách model Ollama không hợp lệ");
                }
                return tags.models().stream()
                        .map(ModelInfo::name)
                        .filter(name -> name != null && !name.isBlank())
                        .filter(name -> !props.isModelExcluded(name))
                        .distinct()
                        .toList();
            });
        } catch (ResourceAccessException e) {
            throw translate(e);
        } catch (RestClientException | JacksonException e) {
            throw new AppException(ErrorCode.OLLAMA_ERROR, "Không thể đọc danh sách model từ Ollama", e);
        }
    }

    public void unloadModel(String model) {
        // keep_alive: 0 yêu cầu Ollama gỡ model khỏi bộ nhớ ngay.
        Map<String, Object> body = Map.of("model", model, "keep_alive", 0);
        try {
            ollamaRestClient
                    .post()
                    .uri("/api/generate")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((request, response) -> {
                        if (response.getStatusCode().value() == 404) throw new AppException(ErrorCode.MODEL_NOT_FOUND);
                        if (response.getStatusCode().isError()) throw new AppException(ErrorCode.OLLAMA_ERROR);
                        return null;
                    });
        } catch (ResourceAccessException e) {
            throw translate(e);
        } catch (RestClientException e) {
            throw new AppException(ErrorCode.OLLAMA_ERROR, "Không thể gỡ model khỏi bộ nhớ Ollama", e);
        }
    }

    /**
     * Xử lý một lượt trò chuyện theo cơ chế truyền dữ liệu liên tục.
     * Chờ đến khi hoàn tất hoặc bị hủy; ngừng đọc dữ liệu (đóng kết nối) khi bị hủy.
     */
    public void streamChat(String model, List<Message> messages, boolean think, StreamListener listener) {
        Map<String, Object> body = Map.of("model", model, "messages", messages, "stream", true, "think", think);
        try {
            ollamaRestClient
                    .post()
                    .uri("/api/chat")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((request, response) -> {
                        int status = response.getStatusCode().value();
                        if (status == 404) throw new AppException(ErrorCode.MODEL_NOT_FOUND);
                        if (response.getStatusCode().isError()) throw new AppException(ErrorCode.OLLAMA_ERROR);
                        readStream(response.getBody(), listener);
                        return null;
                    });
        } catch (ResourceAccessException e) {
            throw translate(e);
        }
    }

    private void readStream(InputStream in, StreamListener listener) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while (listener.isActive() && (line = reader.readLine()) != null) {
            if (line.isBlank()) continue;
            Chunk chunk = parse(line);
            // Không chuyển tiếp nội dung lỗi gốc từ Ollama.
            if (chunk.error() != null) throw new AppException(ErrorCode.OLLAMA_ERROR);
            Chunk.ChunkMessage msg = chunk.message();
            if (msg != null) {
                if (msg.thinking() != null && !msg.thinking().isEmpty()) listener.onThinking(msg.thinking());
                if (msg.content() != null && !msg.content().isEmpty()) listener.onContent(msg.content());
            }
            if (chunk.done()) {
                listener.onDone(toMetrics(chunk));
                return;
            }
        }
        if (listener.isActive()) {
            throw new AppException(ErrorCode.OLLAMA_ERROR, "Luồng phản hồi từ Ollama kết thúc ngoài dự kiến");
        }
    }

    private Chunk parse(String line) {
        try {
            return jsonMapper.readValue(line, Chunk.class);
        } catch (JacksonException e) {
            // Không bao giờ đưa dòng này vào (có thể chứa nội dung do model tạo ra).
            throw new AppException(ErrorCode.OLLAMA_ERROR, "Không thể đọc phản hồi từ Ollama", e);
        }
    }

    private static ChatMetrics toMetrics(Chunk c) {
        Double tps = null;
        if (c.evalCount() != null && c.evalDuration() != null && c.evalDuration() > 0) {
            tps = Math.round(c.evalCount() * 1_000_000_000.0 / c.evalDuration() * 10) / 10.0;
        }
        return new ChatMetrics(
                c.promptEvalCount(), c.evalCount(), nanosToMs(c.totalDuration()), nanosToMs(c.evalDuration()), tps);
    }

    private static Long nanosToMs(Long nanos) {
        return nanos == null ? null : nanos / 1_000_000;
    }

    private static AppException translate(ResourceAccessException e) {
        Throwable cause = e.getCause();
        if (cause instanceof HttpConnectTimeoutException)
            return new AppException(ErrorCode.OLLAMA_UNAVAILABLE, null, e);
        if (cause instanceof HttpTimeoutException || cause instanceof SocketTimeoutException)
            return new AppException(ErrorCode.OLLAMA_TIMEOUT, null, e);
        return new AppException(ErrorCode.OLLAMA_UNAVAILABLE, null, e);
    }
}
