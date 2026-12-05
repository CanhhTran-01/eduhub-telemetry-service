package com.telemetry.controller;

import com.telemetry.dto.ApiResponse;
import com.telemetry.dto.AppProfileResponse;
import com.telemetry.dto.UpdateAppProfileRequest;
import com.telemetry.service.AppProfileService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/profile")
@RequiredArgsConstructor
public class AppProfileController {
    private final AppProfileService profileService;

    @GetMapping
    public ResponseEntity<ApiResponse<AppProfileResponse>> getProfile(HttpServletRequest request) {
        return ApiResponse.ok(profileService.getProfile(), request.getRequestURI())
                .toResponseEntity();
    }

    @PutMapping
    public ResponseEntity<ApiResponse<AppProfileResponse>> updateProfile(
            @Valid @RequestBody UpdateAppProfileRequest body, HttpServletRequest request) {
        return ApiResponse.ok(profileService.updateProfile(body), request.getRequestURI())
                .toResponseEntity();
    }
}
