package com.eduhub.telemetry.controller;

import com.eduhub.telemetry.dto.ApiResponse;
import com.eduhub.telemetry.dto.ChatConfigResponse;
import com.eduhub.telemetry.dto.ChatRequest;
import com.eduhub.telemetry.service.ChatService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {
    private final ChatService chatService;

    @GetMapping("/config")
    public ResponseEntity<ApiResponse<ChatConfigResponse>> config(HttpServletRequest request) {
        return ApiResponse.ok(chatService.getConfig(), request.getRequestURI()).toResponseEntity();
    }

    @GetMapping("/models")
    public ResponseEntity<ApiResponse<ChatConfigResponse>> models(HttpServletRequest request) {
        return ApiResponse.ok(chatService.getConfig(), request.getRequestURI()).toResponseEntity();
    }

    @PostMapping("/stream")
    public SseEmitter stream(@Valid @RequestBody ChatRequest body, HttpServletRequest request) {
        return chatService.stream(body, request.getRequestURI());
    }
}
