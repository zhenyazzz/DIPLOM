package com.portfolio.domain.project.service;

import com.portfolio.domain.api.project.dto.ProjectCardResponse;
import com.portfolio.domain.api.project.dto.ProjectListQuery;
import com.portfolio.domain.api.project.dto.ProjectRegistryStatsResponse;
import java.util.List;
import java.util.UUID;

public interface ProjectQueryService {

    List<ProjectCardResponse> list(String status);

    List<ProjectCardResponse> list(ProjectListQuery query);

    ProjectRegistryStatsResponse stats(ProjectListQuery query);

    ProjectCardResponse get(UUID id);
}
