package com.eduhub.telemetry.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.eduhub.telemetry.dto.ApiResponse;
import com.eduhub.telemetry.exception.AppException;
import com.eduhub.telemetry.exception.ErrorCode;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class ApiResponseTests {
    @Test
    void createsSuccessfulResponseWithData() {
        ApiResponse<String> response = ApiResponse.ok("ready", "/health");

        assertTrue(response.success());
        assertEquals(200, response.status());
        assertEquals("SUCCESS", response.code());
        assertEquals("ready", response.data());
        assertEquals("/health", response.path());
        assertNotNull(response.timestamp());
    }

    @Test
    void createsAcceptedResponse() {
        ApiResponse<String> response = ApiResponse.accepted("queued", "Request queued", "/chat");

        assertTrue(response.success());
        assertEquals(202, response.status());
        assertEquals("ACCEPTED", response.code());
        assertEquals("Request queued", response.message());
    }

    @Test
    void createsErrorResponseWithFieldErrors() {
        List<AppException.FieldError> errors = List.of(new AppException.FieldError("message", "must not be blank"));

        ApiResponse<Object> response = ApiResponse.error(ErrorCode.INVALID_REQUEST, "/chat", errors);

        assertFalse(response.success());
        assertEquals(400, response.status());
        assertEquals("E001", response.code());
        assertNull(response.data());
        assertEquals(errors, response.errors());
    }

    @Test
    void responseEntityUsesJsonContentType() {
        ApiResponse<String> response = ApiResponse.ok("ready", "/health");

        assertEquals(
                MediaType.APPLICATION_JSON,
                response.toResponseEntity().getHeaders().getContentType());
        assertEquals(response, response.toResponseEntity().getBody());
    }
}
