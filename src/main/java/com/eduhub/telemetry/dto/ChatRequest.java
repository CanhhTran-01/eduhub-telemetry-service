package com.eduhub.telemetry.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ChatRequest(
        @NotBlank @Size(max = 8000) String message,
        @NotBlank String model,
        Boolean think,
        @Size(max = 40) List<@Valid Turn> history) {

    public record Turn(
            @NotBlank @Pattern(regexp = "user|assistant") String role, @NotBlank @Size(max = 20000) String content) {}
}
