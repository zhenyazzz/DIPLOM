package com.portfolio.domain.project.service;

import com.portfolio.domain.api.project.dto.CreateProjectLinkRequest;
import com.portfolio.domain.api.project.dto.ProjectLinkResponse;
import java.util.List;
import java.util.UUID;

public interface ProjectLinkService {

    List<ProjectLinkResponse> list(UUID projectId);

    ProjectLinkResponse add(UUID projectId, CreateProjectLinkRequest request);

    void remove(UUID projectId, UUID linkId);
}
