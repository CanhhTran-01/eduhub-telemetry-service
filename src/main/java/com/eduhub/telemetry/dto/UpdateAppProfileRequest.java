package com.eduhub.telemetry.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateAppProfileRequest(
        @NotNull @Size(max = 40) String nickname,
        @NotNull @Size(max = 100) String fullName,
        @Size(max = 1_400_000) String avatar) {}
