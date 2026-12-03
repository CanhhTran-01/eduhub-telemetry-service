package com.eduhub.telemetry.dto;

import java.util.List;

public record ChatConfigResponse(List<String> models, String defaultModel, boolean thinkDefault) {}
