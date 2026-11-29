package com.portfolio.domain.project.service;

import com.portfolio.domain.api.project.dto.ProjectCardResponse;

public interface ProjectEventPublisher {

    void initiativeChanged(ProjectCardResponse card, String eventType, String reason);
}
