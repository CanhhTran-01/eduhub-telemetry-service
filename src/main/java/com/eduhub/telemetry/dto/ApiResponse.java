package com.eduhub.telemetry.dto;

import com.eduhub.telemetry.exception.AppException;
import com.eduhub.telemetry.exception.ErrorCode;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        boolean success,
        int status,
        String code,
        String message,
        T data,
        List<AppException.FieldError> errors,
        String path,
        Instant timestamp) {

    public static <T> ApiResponse<T> ok(T data, String path) {
        return ok(data, "OK", path);
    }

    public static <T> ApiResponse<T> ok(T data, String message, String path) {
        return new ApiResponse<>(true, 200, "SUCCESS", message, data, null, path, Instant.now());
    }

    public static <T> ApiResponse<T> accepted(T data, String message, String path) {
        return new ApiResponse<>(true, 202, "ACCEPTED", message, data, null, path, Instant.now());
    }

    public static <T> ApiResponse<T> error(ErrorCode code, String path) {
        return error(code, code.getMessage(), path);
    }

    public static <T> ApiResponse<T> error(ErrorCode code, String message, String path) {
        return new ApiResponse<>(
                false, code.getStatus().value(), code.getCode(), message, null, null, path, Instant.now());
    }

    public static <T> ApiResponse<T> error(ErrorCode code, String path, List<AppException.FieldError> errors) {
        List<AppException.FieldError> list = (errors == null || errors.isEmpty()) ? null : errors;
        return new ApiResponse<>(
                false, code.getStatus().value(), code.getCode(), code.getMessage(), null, list, path, Instant.now());
    }

    public ResponseEntity<ApiResponse<T>> toResponseEntity() {
        // Chỉ định Content-Type là JSON rõ ràng để tránh lỗi 406 khi header Accept của request là text/event-stream.
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(this);
    }
}
