package com.portfolio.domain.project.service;

import com.portfolio.domain.api.project.dto.ProjectCardResponse;
import com.portfolio.domain.api.project.dto.RegisterProjectRequest;
import com.portfolio.domain.api.project.dto.UpdateProjectRequest;
import java.util.UUID;

public interface ProjectLifecycleService {

    ProjectCardResponse register(RegisterProjectRequest request);

    ProjectCardResponse update(UUID id, UpdateProjectRequest request);

    ProjectCardResponse submit(UUID id);

    ProjectCardResponse startReview(UUID id);

    ProjectCardResponse completeEvaluation(UUID id);

    ProjectCardResponse approveForPortfolio(UUID id);

    ProjectCardResponse returnForRevision(UUID id, String reason);

    ProjectCardResponse reject(UUID id, String reason);

    ProjectCardResponse archive(UUID id);

    ProjectCardResponse unarchive(UUID id);
}
