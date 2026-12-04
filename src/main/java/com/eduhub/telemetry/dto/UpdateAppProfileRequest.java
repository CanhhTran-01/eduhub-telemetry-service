package com.eduhub.telemetry.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateAppProfileRequest(
        @NotNull(message = "Biệt danh không được để trống")
                @Size(max = 40, message = "Biệt danh không được dài quá 40 ký tự")
                String nickname,
        @NotNull(message = "Họ tên không được để trống")
                @Size(max = 100, message = "Họ tên không được dài quá 100 ký tự")
                String fullName,
        @Size(max = 1_400_000, message = "Ảnh đại diện vượt quá dung lượng cho phép") String avatar) {}
