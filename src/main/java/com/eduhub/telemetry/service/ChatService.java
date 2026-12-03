package com.eduhub.telemetry.service;

import com.eduhub.telemetry.client.OllamaClient;
import com.eduhub.telemetry.config.OllamaConfig;
import com.eduhub.telemetry.dto.*;
import com.eduhub.telemetry.exception.AppException;
import com.eduhub.telemetry.exception.ErrorCode;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
@Slf4j
@RequiredArgsConstructor
public class ChatService {

    private final OllamaClient ollamaClient;
    private final OllamaConfig.OllamaProperties props;

    public ChatConfigResponse getConfig() {
        return new ChatConfigResponse(ollamaClient.listModels(), props.defaultModel(), props.thinkDefault());
    }

    /** Kiểm tra dữ liệu trước, sau đó thực hiện streaming trên một virtual thread. */
    public SseEmitter stream(ChatRequest request, String path) {
        if (!ollamaClient.listModels().contains(request.model())) throw new AppException(ErrorCode.MODEL_NOT_FOUND);
        boolean think = request.think() != null ? request.think() : props.thinkDefault();
        List<OllamaClient.Message> messages = buildMessages(request);

        SseEmitter emitter = new SseEmitter(props.sseTimeoutSeconds() * 1000L);
        AtomicBoolean cancelled = new AtomicBoolean(false);
        emitter.onCompletion(() -> cancelled.set(true));
        emitter.onTimeout(() -> cancelled.set(true));
        emitter.onError(e -> cancelled.set(true));

        String model = request.model();
        Thread.ofVirtual().name("chat-stream").start(() -> pump(emitter, cancelled, model, think, messages, path));
        return emitter;
    }

    private void pump(
            SseEmitter emitter,
            AtomicBoolean cancelled,
            String model,
            boolean think,
            List<OllamaClient.Message> messages,
            String path) {
        try {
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
                    // TODO: save AiUsageLog (source=CHAT_TEST, status=SUCCESS, extra={"think":..}) once entity exists
                    log.info(
                            "chat done model={} think={} promptTokens={} completionTokens={} tps={}",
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
                // TODO: save AiUsageLog with status=CANCELLED
                log.info("chat cancelled model={} think={}", model, think);
            }
            completeQuietly(emitter);
        } catch (StreamAbortedException e) {
            log.info("chat client disconnected model={} think={}", model, think);
            completeQuietly(emitter);
        } catch (AppException e) {
            log.warn("chat stream failed code={}", e.getErrorCode().getCode());
            sendError(emitter, path, e.getErrorCode(), e.getMessage());
            completeQuietly(emitter);
        } catch (Exception e) {
            // Class name only: messages may carry payload fragments
            log.error("chat stream unexpected type={}", e.getClass().getSimpleName());
            sendError(emitter, path, ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.getMessage());
            completeQuietly(emitter);
        }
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
        } catch (IOException | IllegalStateException e) {
            cancelled.set(true);
            throw new StreamAbortedException();
        }
    }

    private void sendError(SseEmitter emitter, String path, ErrorCode code, String message) {
        try {
            emitter.send(SseEmitter.event()
                    .name("error")
                    .data(ApiResponse.<Void>error(code, message, path), MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException ignored) {
            // client already gone
        }
    }

    private void completeQuietly(SseEmitter emitter) {
        try {
            emitter.complete();
        } catch (RuntimeException ignored) {
            // already completed
        }
    }

    private static final class StreamAbortedException extends RuntimeException {
        StreamAbortedException() {
            super(null, null, false, false);
        }
    }
}
