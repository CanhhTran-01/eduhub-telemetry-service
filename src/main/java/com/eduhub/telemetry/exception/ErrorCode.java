package com.eduhub.telemetry.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@AllArgsConstructor
@Getter
public enum ErrorCode {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "Request is invalid", "E001"),
    UNAUTHORIZED_API_KEY(HttpStatus.UNAUTHORIZED, "API key is missing or invalid", "E002"),
    MODEL_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "Model is not allowed", "E003"),
    MODEL_NOT_FOUND(HttpStatus.NOT_FOUND, "Model is not available in Ollama", "E004"),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "Resource not found", "E005"),
    OLLAMA_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Cannot connect to Ollama", "E006"),
    OLLAMA_TIMEOUT(HttpStatus.GATEWAY_TIMEOUT, "Ollama timed out", "E007"),
    OLLAMA_ERROR(HttpStatus.BAD_GATEWAY, "Ollama returned an error", "E008"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected server error", "E009");

    private final HttpStatus status;
    private final String message;
    private final String code;
}
