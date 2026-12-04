package com.eduhub.telemetry.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;

@AllArgsConstructor
@Getter
public enum ErrorCode {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "Yêu cầu không hợp lệ", "E001"),
    UNAUTHORIZED_API_KEY(HttpStatus.UNAUTHORIZED, "API key bị thiếu hoặc không hợp lệ", "E002"),
    MODEL_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "Model không nằm trong danh sách cho phép", "E003"),
    MODEL_NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy model trong Ollama", "E004"),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy tài nguyên", "E005"),
    OLLAMA_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Không thể kết nối tới Ollama", "E006"),
    OLLAMA_TIMEOUT(HttpStatus.GATEWAY_TIMEOUT, "Ollama phản hồi quá thời gian chờ", "E007"),
    OLLAMA_ERROR(HttpStatus.BAD_GATEWAY, "Ollama trả về lỗi", "E008"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Đã xảy ra lỗi không mong muốn", "E009"),
    SSE_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Lỗi khi gửi sự kiện SSE", "E010");

    private final HttpStatus status;
    private final String message;
    private final String code;
}
