package com.portfolio.domain.api.reference.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record StrategicGoalCreateRequest(
        @NotBlank @Size(max = 50) String code,
        @NotBlank @Size(max = 200) String name,
        @Size(max = 4000) String description,
        @Min(1) Integer priority,
        Boolean active) {}
