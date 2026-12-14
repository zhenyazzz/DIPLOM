package com.portfolio.domain.api.project.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CreateProjectLinkRequest(@NotNull UUID toProjectId, @NotBlank String linkType) {}
