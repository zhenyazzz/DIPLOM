package com.portfolio.domain.api.project;

import com.portfolio.domain.api.project.dto.CreateProjectLinkRequest;
import com.portfolio.domain.api.project.dto.ProjectLinkResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;

@RequestMapping("/api/v1/projects/{projectId}/links")
public interface ProjectLinkApi {

    @GetMapping
    List<ProjectLinkResponse> list(@PathVariable UUID projectId);

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ProjectLinkResponse add(@PathVariable UUID projectId, @Valid @RequestBody CreateProjectLinkRequest request);

    @DeleteMapping("/{linkId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable UUID projectId, @PathVariable UUID linkId);
}
