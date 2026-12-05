package com.telemetry.service;

import com.telemetry.client.OllamaClient;
import com.telemetry.config.OllamaConfig;
import com.telemetry.dto.*;
import com.telemetry.entity.AiUsageLog;
import com.telemetry.exception.AppException;
import com.telemetry.exception.ErrorCode;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
@Slf4j
@RequiredArgsConstructor
public class ChatService {
    private final OllamaClient ollamaClient;
    private final OllamaConfig.OllamaProperties props;
    private final AiUsageLogService aiUsageLogService;
    private final ModelLifecycleService modelLifecycleService;

    public ChatConfigResponse getConfig() {
        String defaultModel = props.isModelExcluded(props.defaultModel()) ? null : props.defaultModel();
        return new ChatConfigResponse(ollamaClient.listModels(), defaultModel, props.thinkDefault());
    }

    /** Kiểm tra dữ liệu trước, sau đó truyền dữ liệu trên một luồng ảo. */
    public SseEmitter stream(ChatRequest request, String path) {
        boolean think = request.think() != null ? request.think() : props.thinkDefault();
        String model = request.model();
        String eventId = UUID.randomUUID().toString();
        Instant occurredAt = Instant.now();
        requireModelExists(model, eventId, think, occurredAt);

        List<OllamaClient.Message> messages = buildMessages(request);

        SseEmitter emitter = new SseEmitter(props.sseTimeoutSeconds() * 1000L);
        AtomicBoolean cancelled = new AtomicBoolean(false);
        emitter.onCompletion(() -> cancelled.set(true));
        emitter.onTimeout(() -> cancelled.set(true));
        emitter.onError(e -> cancelled.set(true));

        Thread.ofVirtual()
                .name("chat-stream")
                .start(() -> pump(emitter, cancelled, model, think, messages, path, eventId, occurredAt));
        return emitter;
    }

    /** Đảm bảo model tồn tại trên Ollama, ghi usage lỗi nếu không hợp lệ. */
    private void requireModelExists(String model, String eventId, boolean think, Instant occurredAt) {
        try {
            if (!ollamaClient.listModels().contains(model)) {
                throw new AppException(ErrorCode.MODEL_NOT_FOUND);
            }
        } catch (AppException e) {
            recordUsage(
                    eventId,
                    model,
                    think,
                    occurredAt,
                    null,
                    statusFor(e),
                    e.getErrorCode().getCode());
            throw e;
        } catch (RuntimeException e) {
            recordUsage(
                    eventId,
                    model,
                    think,
                    occurredAt,
                    null,
                    AiUsageLog.Status.ERROR,
                    ErrorCode.INTERNAL_ERROR.getCode());
            throw e;
        }
    }

    private void pump(
            SseEmitter emitter,
            AtomicBoolean cancelled,
            String model,
            boolean think,
            List<OllamaClient.Message> messages,
            String path,
            String eventId,
            Instant occurredAt) {
        AtomicBoolean usageRecorded = new AtomicBoolean(false);
        boolean modelAcquired = false;
        try {
            modelAcquired = modelLifecycleService.beginStream(model, () -> !cancelled.get());
            if (!modelAcquired) {
                recordUsageOnce(
                        usageRecorded, eventId, model, think, occurredAt, null, AiUsageLog.Status.CANCELLED, null);
                log.info("Đã hủy yêu cầu chat đang chờ model: model={} suy_nghĩ={}", model, think);
                completeQuietly(emitter);
                return;
            }
            send(emitter, cancelled, "meta", new ChatMeta(model, think));
            ollamaClient.streamChat(model, messages, think, new OllamaClient.StreamListener() {
                @Override
                public void onThinking(String text) {
                    send(emitter, cancelled, "thinking", new ChatChunk(text));
                }

                @Override
                public void onContent(String text) {
                    send(emitter, cancelled, "token", new ChatChunk(text));
                }

                @Override
                public void onDone(ChatMetrics m) {
                    recordUsageOnce(
                            usageRecorded, eventId, model, think, occurredAt, m, AiUsageLog.Status.SUCCESS, null);
                    log.info(
                            "Trò chuyện hoàn tất: model={} thinking={} token_đầu_vào={} token_đầu_ra={} token_mỗi_giây={}",
                            model,
                            think,
                            m.promptTokens(),
                            m.completionTokens(),
                            m.tokensPerSecond());
                    send(emitter, cancelled, "done", ApiResponse.ok(m, path));
                }

                @Override
                public boolean isActive() {
                    return !cancelled.get();
                }
            });
            if (cancelled.get()) {
                recordUsageOnce(
                        usageRecorded, eventId, model, think, occurredAt, null, AiUsageLog.Status.CANCELLED, null);
                log.info("Đã hủy trò chuyện: model={} suy_nghĩ={}", model, think);
            }
            completeQuietly(emitter);
        } catch (StreamAbortedException e) {
            recordUsageOnce(usageRecorded, eventId, model, think, occurredAt, null, AiUsageLog.Status.CANCELLED, null);
            log.info("Người dùng đã ngắt kết nối: model={} suy_nghĩ={}", model, think);
            completeQuietly(emitter);
        } catch (AppException e) {
            recordUsageOnce(
                    usageRecorded,
                    eventId,
                    model,
                    think,
                    occurredAt,
                    null,
                    statusFor(e),
                    e.getErrorCode().getCode());
            log.warn("Luồng trò chuyện thất bại: mã_lỗi={}", e.getErrorCode().getCode());
            sendError(emitter, path, e.getErrorCode(), e.getMessage());
            completeQuietly(emitter);
        } catch (Exception e) {
            recordUsageOnce(
                    usageRecorded,
                    eventId,
                    model,
                    think,
                    occurredAt,
                    null,
                    AiUsageLog.Status.ERROR,
                    ErrorCode.INTERNAL_ERROR.getCode());
            // Chỉ ghi tên lớp ngoại lệ vì thông báo có thể chứa một phần dữ liệu.
            log.error("Luồng trò chuyện gặp lỗi bất ngờ: loại={}", e.getClass().getSimpleName());
            sendError(emitter, path, ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.getMessage());
            completeQuietly(emitter);
        } finally {
            if (modelAcquired) modelLifecycleService.endStream(model);
        }
    }

    private void recordUsageOnce(
            AtomicBoolean recorded,
            String eventId,
            String model,
            boolean think,
            Instant occurredAt,
            ChatMetrics metrics,
            AiUsageLog.Status status,
            String errorCode) {
        if (recorded.compareAndSet(false, true)) {
            recordUsage(eventId, model, think, occurredAt, metrics, status, errorCode);
        }
    }

    private void recordUsage(
            String eventId,
            String model,
            boolean think,
            Instant occurredAt,
            ChatMetrics metrics,
            AiUsageLog.Status status,
            String errorCode) {
        long elapsedMs = Math.max(0, Duration.between(occurredAt, Instant.now()).toMillis());
        aiUsageLogService.record(AiUsageLog.builder()
                .eventId(eventId)
                .source(AiUsageLog.Source.SELF.name())
                .feature("chat")
                .model(model)
                .promptTokens(metrics == null ? null : metrics.promptTokens())
                .completionTokens(metrics == null ? null : metrics.completionTokens())
                .totalDurationMs(
                        metrics == null || metrics.totalDurationMs() == null ? elapsedMs : metrics.totalDurationMs())
                .evalDurationMs(metrics == null ? null : metrics.evalDurationMs())
                .tokensPerSecond(metrics == null ? null : metrics.tokensPerSecond())
                .status(status)
                .errorMessage(errorCode)
                .extra("{\"think\":" + think + "}")
                .occurredAt(occurredAt)
                .build());
    }

    private AiUsageLog.Status statusFor(AppException e) {
        return e.getErrorCode() == ErrorCode.OLLAMA_TIMEOUT ? AiUsageLog.Status.TIMEOUT : AiUsageLog.Status.ERROR;
    }

    private List<OllamaClient.Message> buildMessages(ChatRequest request) {
        List<OllamaClient.Message> list = new ArrayList<>();
        if (request.history() != null) {
            request.history().forEach(t -> list.add(new OllamaClient.Message(t.role(), t.content())));
        }
        list.add(new OllamaClient.Message("user", request.message()));
        return list;
    }

    private void send(SseEmitter emitter, AtomicBoolean cancelled, String event, Object payload) {
        try {
            emitter.send(SseEmitter.event().name(event).data(payload, MediaType.APPLICATION_JSON));
        } catch (AsyncRequestNotUsableException e) {
            cancelled.set(true);
            throw new StreamAbortedException();
        } catch (IOException | IllegalStateException e) {
            cancelled.set(true);
            throw new AppException(ErrorCode.SSE_ERROR, "Lỗi khi gửi sự kiện SSE", e);
        }
    }

    private void sendError(SseEmitter emitter, String path, ErrorCode code, String message) {
        try {
            emitter.send(SseEmitter.event()
                    .name("error")
                    .data(ApiResponse.<Void>error(code, message, path), MediaType.APPLICATION_JSON));
        } catch (AsyncRequestNotUsableException ignored) {
            // Client đã ngắt kết nối; không thể gửi thêm sự kiện SSE.
        } catch (IOException | IllegalStateException ignored) {
            // Kết nối phía người dùng đã đóng.
        }
    }

    private void completeQuietly(SseEmitter emitter) {
        try {
            emitter.complete();
        } catch (RuntimeException ignored) {
            // Luồng đã được hoàn tất trước đó.
        }
    }

    private static final class StreamAbortedException extends RuntimeException {
        StreamAbortedException() {
            super(null, null, false, false);
        }
    }
}
