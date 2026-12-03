package com.eduhub.telemetry.exception;

import java.util.List;
import lombok.Getter;

@Getter
public class AppException extends RuntimeException {
    private final ErrorCode errorCode;
    private final List<FieldError> errors;

    public record FieldError(String field, String reason) {}

    public AppException(ErrorCode errorCode) {
        this(errorCode, null, List.of(), null);
    }

    public AppException(ErrorCode errorCode, String message) {
        this(errorCode, message, List.of(), null);
    }

    public AppException(ErrorCode errorCode, List<FieldError> errors) {
        this(errorCode, null, errors, null);
    }

    public AppException(ErrorCode errorCode, String message, Throwable cause) {
        this(errorCode, message, List.of(), cause);
    }

    private AppException(ErrorCode errorCode, String message, List<FieldError> errors, Throwable cause) {
        super(message != null ? message : errorCode.getMessage(), cause);
        this.errorCode = errorCode;
        this.errors = errors == null ? List.of() : errors;
    }
}
