package com.eduhub.telemetry.exception;

import com.eduhub.telemetry.dto.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(AppException.class)
    public ResponseEntity<ApiResponse<Void>> handleApp(AppException e, HttpServletRequest req) {
        // log code + path only
        log.warn("AppException: code={} path={}", e.getErrorCode().getCode(), req.getRequestURI());
        ApiResponse<Void> body = e.getErrors().isEmpty()
                ? ApiResponse.error(e.getErrorCode(), e.getMessage(), req.getRequestURI())
                : ApiResponse.error(e.getErrorCode(), req.getRequestURI(), e.getErrors());
        return body.toResponseEntity();
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleBodyValidation(
            MethodArgumentNotValidException e, HttpServletRequest req) {
        List<AppException.FieldError> errors = e.getBindingResult().getFieldErrors().stream()
                .map(fe -> new AppException.FieldError(fe.getField(), fe.getDefaultMessage()))
                .toList();
        return invalid(req, errors);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraint(ConstraintViolationException e, HttpServletRequest req) {
        List<AppException.FieldError> errors = e.getConstraintViolations().stream()
                .map(v -> new AppException.FieldError(v.getPropertyPath().toString(), v.getMessage()))
                .toList();
        return invalid(req, errors);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(
            MethodArgumentTypeMismatchException e, HttpServletRequest req) {
        return invalid(req, List.of(new AppException.FieldError(e.getName(), "invalid value type")));
    }

    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        HandlerMethodValidationException.class,
        HttpRequestMethodNotSupportedException.class,
        HttpMediaTypeNotSupportedException.class
    })
    public ResponseEntity<ApiResponse<Void>> handleMalformed(HttpServletRequest req) {
        return invalid(req, List.of());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(HttpServletRequest req) {
        return ApiResponse.<Void>error(ErrorCode.RESOURCE_NOT_FOUND, req.getRequestURI())
                .toResponseEntity();
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception e, HttpServletRequest req) {
        // Class name only: exception messages may carry payload fragments
        log.error("Unexpected error type={} path={}", e.getClass().getSimpleName(), req.getRequestURI());
        return ApiResponse.<Void>error(ErrorCode.INTERNAL_ERROR, req.getRequestURI())
                .toResponseEntity();
    }

    private ResponseEntity<ApiResponse<Void>> invalid(HttpServletRequest req, List<AppException.FieldError> errors) {
        log.warn("Invalid request path={}", req.getRequestURI());
        return ApiResponse.<Void>error(ErrorCode.INVALID_REQUEST, req.getRequestURI(), errors)
                .toResponseEntity();
    }
}
