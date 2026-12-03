package com.eduhub.telemetry.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.eduhub.telemetry.dto.ChatRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ChatRequestValidationTests {
    private final Validator validator =
            Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void acceptsRequestWithValidTurn() {
        ChatRequest request = new ChatRequest("Hello", "llama3", false, List.of(new ChatRequest.Turn("user", "Hi")));

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void rejectsBlankMessageAndModel() {
        ChatRequest request = new ChatRequest(" ", " ", null, null);

        Set<String> invalidFields = validator.validate(request).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(Collectors.toSet());

        assertEquals(Set.of("message", "model"), invalidFields);
    }

    @Test
    void validatesNestedTurnFields() {
        ChatRequest request = new ChatRequest("Hello", "llama3", null, List.of(new ChatRequest.Turn("system", "")));

        Set<String> invalidFields = validator.validate(request).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(Collectors.toSet());

        assertEquals(Set.of("history[0].role", "history[0].content"), invalidFields);
    }
}
