package com.eduhub.telemetry.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ChatRequest(
        @NotBlank(message = "Tin nhắn không được để trống")
                @Size(max = 8000, message = "Tin nhắn không được dài quá 8.000 ký tự")
                String message,
        @NotBlank(message = "Model không được để trống") String model,
        Boolean think,
        @Size(max = 40, message = "Lịch sử trò chuyện không được vượt quá 40 lượt") List<@Valid Turn> history) {

    public record Turn(
            @NotBlank(message = "Vai trò không được để trống")
                    @Pattern(regexp = "user|assistant", message = "Vai trò chỉ được là user hoặc assistant")
                    String role,
            @NotBlank(message = "Nội dung không được để trống")
                    @Size(max = 20000, message = "Nội dung không được dài quá 20.000 ký tự")
                    String content) {}
}
