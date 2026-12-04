package com.eduhub.telemetry.service;

import com.eduhub.telemetry.client.OllamaClient;
import com.eduhub.telemetry.exception.AppException;
import com.eduhub.telemetry.exception.ErrorCode;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class ModelLifecycleService {
    private final OllamaClient ollamaClient;

    private final ReentrantLock lock = new ReentrantLock(true);
    private final Condition noActiveStreams = lock.newCondition();
    private String activeModel;
    private int activeStreams;

    /**
     * Bắt đầu một luồng chat mới, isActive cho biết có muốn giữ lượt không.
     * Chỉ cho phép một model hoạt động tại một thời điểm; các lượt cùng model có thể chạy song parallel.
     * Trả về false nếu người dùng đã dừng yêu cầu trong lúc chờ model trước kết thúc.
     */
    public boolean beginStream(String model, BooleanSupplier isActive) {
        lock.lock();
        try {
            while (true) {
                if (!isActive.getAsBoolean()) return false;
                if (activeModel == null) {
                    activeModel = model;
                    activeStreams = 1;
                    return true;
                }
                if (activeModel.equals(model)) {
                    activeStreams++;
                    return true;
                }
                if (activeStreams > 0) {
                    noActiveStreams.await();
                    continue; // ép thread quay lại đầu loop phải kiểm tra lại trước khi unload.
                }

                String previousModel = activeModel;
                ollamaClient.unloadModel(previousModel);
                log.info("Đã gỡ model cũ khỏi bộ nhớ Ollama: model={}", previousModel);
                activeModel = null;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Việc chờ lượt chat kết thúc bị gián đoạn", e);
        } finally {
            lock.unlock();
        }
    }

    public void endStream(String model) {
        lock.lock();
        try {
            if (!model.equals(activeModel) || activeStreams <= 0) {
                throw new IllegalStateException("Không có lượt chat đang chạy cho model " + model);
            }
            activeStreams--;
            if (activeStreams == 0) noActiveStreams.signalAll();
        } finally {
            lock.unlock();
        }
    }
}
