package com.portfolio.domain.project;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.portfolio.domain.api.project.dto.CreateProjectLinkRequest;
import com.portfolio.domain.api.project.dto.ProjectLinkResponse;
import com.portfolio.domain.error.DomainException;
import com.portfolio.domain.project.entity.ProjectEntity;
import com.portfolio.domain.project.entity.ProjectLinkEntity;
import com.portfolio.domain.project.repository.ProjectLinkRepository;
import com.portfolio.domain.project.repository.ProjectRepository;
import com.portfolio.domain.project.service.impl.ProjectLinkServiceImpl;
import com.portfolio.domain.project.support.ProjectLinkTypes;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class ProjectLinkServiceTest {

    private static final UUID PROJECT_A = UUID.fromString("00000000-0000-4000-8000-0000000000a1");
    private static final UUID PROJECT_B = UUID.fromString("00000000-0000-4000-8000-0000000000b1");
    private static final UUID PROJECT_C = UUID.fromString("00000000-0000-4000-8000-0000000000c1");

    @Mock
    private ProjectRepository projects;

    @Mock
    private ProjectLinkRepository links;

    private ProjectLinkServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ProjectLinkServiceImpl(projects, links);
    }

    @Test
    void addRejectsSelfLink() {
        assertThatThrownBy(() -> service.add(PROJECT_A, new CreateProjectLinkRequest(PROJECT_A, "DEPENDENCY")))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getCode())
                .isEqualTo("SELF_LINK");
        verify(links, never()).saveAndFlush(any());
    }

    @Test
    void addRejectsDependencyCycle() {
        when(projects.findById(any())).thenReturn(Optional.of(new ProjectEntity()));
        when(links.existsByFromProjectIdAndToProjectIdAndLinkType(PROJECT_C, PROJECT_A, ProjectLinkTypes.DEPENDENCY))
                .thenReturn(false);
        when(links.findByLinkType(ProjectLinkTypes.DEPENDENCY))
                .thenReturn(List.of(edge(PROJECT_A, PROJECT_B), edge(PROJECT_B, PROJECT_C)));

        assertThatThrownBy(() -> service.add(PROJECT_C, new CreateProjectLinkRequest(PROJECT_A, "dependency")))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException error = (DomainException) ex;
                    assertThat(error.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(error.getCode()).isEqualTo("DEPENDENCY_CYCLE");
                });
        verify(links, never()).saveAndFlush(any());
    }

    @Test
    void mutualExclusionStoresCanonicalOrder() {
        when(projects.findById(any())).thenReturn(Optional.of(new ProjectEntity()));
        when(links.existsByFromProjectIdAndToProjectIdAndLinkType(
                        PROJECT_A, PROJECT_B, ProjectLinkTypes.MUTUAL_EXCLUSION))
                .thenReturn(false);
        when(links.saveAndFlush(any())).thenAnswer(invocation -> {
            ProjectLinkEntity entity = invocation.getArgument(0);
            entity.setId(UUID.randomUUID());
            entity.setCreatedAt(Instant.parse("2026-06-01T00:00:00Z"));
            return entity;
        });

        ProjectLinkResponse created =
                service.add(PROJECT_B, new CreateProjectLinkRequest(PROJECT_A, "MUTUAL_EXCLUSION"));

        ArgumentCaptor<ProjectLinkEntity> captor = ArgumentCaptor.forClass(ProjectLinkEntity.class);
        verify(links).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getFromProjectId()).isEqualTo(PROJECT_A);
        assertThat(captor.getValue().getToProjectId()).isEqualTo(PROJECT_B);
        assertThat(created.linkType()).isEqualTo(ProjectLinkTypes.MUTUAL_EXCLUSION);
        assertThat(created.fromProjectId()).isEqualTo(PROJECT_A);
    }

    @Test
    void addRejectsDuplicate() {
        when(projects.findById(any())).thenReturn(Optional.of(new ProjectEntity()));
        when(links.existsByFromProjectIdAndToProjectIdAndLinkType(PROJECT_A, PROJECT_B, ProjectLinkTypes.DEPENDENCY))
                .thenReturn(true);

        assertThatThrownBy(() -> service.add(PROJECT_A, new CreateProjectLinkRequest(PROJECT_B, "DEPENDENCY")))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    private static ProjectLinkEntity edge(UUID fromId, UUID toId) {
        ProjectLinkEntity link = new ProjectLinkEntity();
        link.setId(UUID.randomUUID());
        link.setFromProjectId(fromId);
        link.setToProjectId(toId);
        link.setLinkType(ProjectLinkTypes.DEPENDENCY);
        return link;
    }
}
