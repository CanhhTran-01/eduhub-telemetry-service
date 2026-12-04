package com.eduhub.telemetry.dto;

import java.util.List;

public record AiUsageBreakdownResponse(
        List<AiUsageGroupResponse> models, List<AiUsageGroupResponse> features, List<AiUsageGroupResponse> sources) {}
