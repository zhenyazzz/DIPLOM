package com.portfolio.domain.project.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.portfolio.common.security.context.SecuritySupport;
import com.portfolio.domain.api.project.dto.ProjectCardResponse;
import com.portfolio.domain.api.project.dto.RegisterProjectRequest;
import com.portfolio.domain.api.project.dto.UpdateProjectRequest;
import com.portfolio.domain.error.DomainException;
import com.portfolio.domain.project.service.ProjectLifecycleService;
import com.portfolio.domain.project.service.ProjectQueryService;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class ProjectCommandControllerTest {

    private static final UUID PROJECT_ID = UUID.fromString("00000000-0000-4000-8000-000000000701");
    private static final UUID OWNER_ID = UUID.fromString("00000000-0000-4000-8000-000000000011");
    private static final UUID OTHER_ID = UUID.fromString("00000000-0000-4000-8000-000000000012");
    private static final UUID DEPARTMENT_ID = UUID.fromString("00000000-0000-4000-8000-000000000101");

    @Mock
    private ProjectLifecycleService lifecycle;

    @Mock
    private ProjectQueryService queries;

    @Mock
    private SecuritySupport security;

    @InjectMocks
    private ProjectCommandController controller;

    @Test
    void registerForcesOwnerFromSecurityContext() {
        RegisterProjectRequest incoming = new RegisterProjectRequest(
                "P-1", "Title", "Desc", DEPARTMENT_ID, OTHER_ID, BigDecimal.TEN, List.of(), null, null, null, null, null);
        ProjectCardResponse card = card(OWNER_ID);
        when(security.requireUserId()).thenReturn(OWNER_ID);
        when(lifecycle.register(any())).thenReturn(card);

        ProjectCardResponse result = controller.register(incoming);

        assertThat(result).isSameAs(card);
        ArgumentCaptor<RegisterProjectRequest> captor = ArgumentCaptor.forClass(RegisterProjectRequest.class);
        verify(lifecycle).register(captor.capture());
        assertThat(captor.getValue().ownerId()).isEqualTo(OWNER_ID);
        assertThat(captor.getValue().code()).isEqualTo("P-1");
    }

    @Test
    void submitAllowsAdminWithoutOwnerCheck() {
        when(security.hasRole("ADMIN")).thenReturn(true);
        ProjectCardResponse card = card(OWNER_ID);
        when(lifecycle.submit(PROJECT_ID)).thenReturn(card);

        assertThat(controller.submit(PROJECT_ID)).isSameAs(card);
        verify(queries, never()).get(any());
        verify(lifecycle).submit(PROJECT_ID);
    }

    @Test
    void submitAllowsOwner() {
        when(security.hasRole("ADMIN")).thenReturn(false);
        when(queries.get(PROJECT_ID)).thenReturn(card(OWNER_ID));
        when(security.requireUserId()).thenReturn(OWNER_ID);
        ProjectCardResponse card = card(OWNER_ID);
        when(lifecycle.submit(PROJECT_ID)).thenReturn(card);

        assertThat(controller.submit(PROJECT_ID)).isSameAs(card);
        verify(lifecycle).submit(PROJECT_ID);
    }

    @Test
    void submitRejectsNonOwnerNonAdmin() {
        when(security.hasRole("ADMIN")).thenReturn(false);
        when(queries.get(PROJECT_ID)).thenReturn(card(OWNER_ID));
        when(security.requireUserId()).thenReturn(OTHER_ID);

        assertThatThrownBy(() -> controller.submit(PROJECT_ID))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException domain = (DomainException) ex;
                    assertThat(domain.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(domain.getCode()).isEqualTo("FORBIDDEN");
                });
        verify(lifecycle, never()).submit(any());
    }

    @Test
    void submitRejectsMissingOwnerOnCard() {
        when(security.hasRole("ADMIN")).thenReturn(false);
        when(queries.get(PROJECT_ID)).thenReturn(card(null));
        when(security.requireUserId()).thenReturn(OWNER_ID);

        assertThatThrownBy(() -> controller.submit(PROJECT_ID)).isInstanceOf(DomainException.class);
        verify(lifecycle, never()).submit(any());
    }

    @Test
    void updateRejectsNonOwner() {
        when(security.hasRole("ADMIN")).thenReturn(false);
        when(queries.get(PROJECT_ID)).thenReturn(card(OWNER_ID));
        when(security.requireUserId()).thenReturn(OTHER_ID);

        assertThatThrownBy(() -> controller.update(PROJECT_ID, updateRequest()))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getCode())
                .isEqualTo("FORBIDDEN");
        verify(lifecycle, never()).update(any(), any());
    }

    @Test
    void deleteDelegatesToArchive() {
        ProjectCardResponse card = card(OWNER_ID);
        when(lifecycle.archive(PROJECT_ID)).thenReturn(card);

        assertThat(controller.delete(PROJECT_ID)).isSameAs(card);
        verify(lifecycle).archive(PROJECT_ID);
    }

    private static UpdateProjectRequest updateRequest() {
        return new UpdateProjectRequest(
                "Title", null, null, DEPARTMENT_ID, BigDecimal.TEN, List.of(), null, null, null, null, null);
    }

    private static ProjectCardResponse card(UUID ownerId) {
        return new ProjectCardResponse(
                PROJECT_ID, "P-1", "Title", "Desc", "DRAFT", BigDecimal.TEN, null, ownerId, List.of(), null, null, null, null, null, null);
    }
}
