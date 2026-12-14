package com.portfolio.domain.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.portfolio.domain.api.scoring.dto.CreateScoringModelRequest;
import com.portfolio.domain.api.scoring.dto.CriterionWriteRequest;
import com.portfolio.domain.api.scoring.dto.ModelWeightInput;
import com.portfolio.domain.api.scoring.dto.ScoringModelResponse;
import com.portfolio.domain.error.DomainException;
import com.portfolio.domain.audit.service.AuditService;
import com.portfolio.domain.messaging.StaleRunMarker;
import com.portfolio.domain.portfolio.service.PortfolioNotifier;
import com.portfolio.domain.scoring.entity.CriterionEntity;
import com.portfolio.domain.scoring.entity.ModelWeightEntity;
import com.portfolio.domain.scoring.entity.ModelWeightId;
import com.portfolio.domain.scoring.entity.ScoringModelEntity;
import com.portfolio.domain.scoring.repository.CriterionRepository;
import com.portfolio.domain.scoring.repository.ModelWeightRepository;
import com.portfolio.domain.scoring.repository.ScoringModelRepository;
import com.portfolio.domain.scoring.service.ScoringCommandService;
import com.portfolio.domain.scoring.service.ScoringQueryService;
import com.portfolio.domain.scoring.service.impl.ScoringCommandServiceImpl;
import java.math.BigDecimal;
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
class ScoringCommandServiceTest {

    private static final UUID CRITERION_ID = UUID.fromString("00000000-0000-4000-8000-000000000401");
    private static final UUID OTHER_CRITERION_ID = UUID.fromString("00000000-0000-4000-8000-000000000402");
    private static final UUID MODEL_ID = UUID.fromString("00000000-0000-4000-8000-000000000551");
    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");

    @Mock
    private CriterionRepository criteria;

    @Mock
    private ScoringModelRepository models;

    @Mock
    private ModelWeightRepository weights;

    @Mock
    private ScoringQueryService queries;

    @Mock
    private StaleRunMarker runs;

    @Mock
    private PortfolioNotifier notifier;

    @Mock
    private AuditService audit;

    private ScoringCommandService service;

    @BeforeEach
    void setUp() {
        service = new ScoringCommandServiceImpl(criteria, models, weights, queries, runs, notifier, audit);
    }

    @Test
    void createCriterionRejectsDuplicateCode() {
        when(criteria.findByCode("RISK")).thenReturn(Optional.of(new CriterionEntity()));

        assertThatThrownBy(() -> service.createCriterion(criterion("RISK", "MAX", true)))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException error = (DomainException) ex;
                    assertThat(error.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(error.getCode()).isEqualTo("DUPLICATE_CODE");
                });
        verify(criteria, never()).saveAndFlush(any());
    }

    @Test
    void createModelVersionStoresDraftWeightsAndCriterionFlags() {
        CriterionEntity fit = criterionEntity(CRITERION_ID, "MAX", true);
        when(criteria.findById(CRITERION_ID)).thenReturn(Optional.of(fit));
        when(models.maxVersionNoByCode("SAW_NEXT")).thenReturn(1);
        when(models.saveAndFlush(any())).thenAnswer(invocation -> {
            ScoringModelEntity entity = invocation.getArgument(0);
            entity.setId(MODEL_ID);
            return entity;
        });
        when(queries.getModel(MODEL_ID)).thenReturn(modelResponse("DRAFT"));

        ScoringModelResponse response = service.createModel(
                new CreateScoringModelRequest(
                        "SAW_NEXT",
                        "Next",
                        null,
                        null,
                        null,
                        List.of(new ModelWeightInput(
                                CRITERION_ID, new BigDecimal("1.000000000"), "min", false, null, null, null))),
                ACTOR_ID);

        assertThat(response.status()).isEqualTo("DRAFT");
        assertThat(fit.getDirection()).isEqualTo("MIN");
        assertThat(fit.isMandatory()).isFalse();
        ArgumentCaptor<ScoringModelEntity> stored = ArgumentCaptor.forClass(ScoringModelEntity.class);
        verify(models).saveAndFlush(stored.capture());
        assertThat(stored.getValue().getVersionNo()).isEqualTo(2);
        assertThat(stored.getValue().getStatus()).isEqualTo("DRAFT");
        assertThat(stored.getValue().getMethod()).isEqualTo("SAW");
        assertThat(stored.getValue().getMissingPolicy()).isEqualTo("REJECT_PROJECT");
        assertThat(stored.getValue().getCreatedBy()).isEqualTo(ACTOR_ID);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ModelWeightEntity>> weightRows = ArgumentCaptor.forClass(List.class);
        verify(weights).saveAll(weightRows.capture());
        assertThat(weightRows.getValue()).singleElement().satisfies(row -> {
            assertThat(row.getWeight()).isEqualByComparingTo("1");
            assertThat(row.getId().getCriterionId()).isEqualTo(CRITERION_ID);
            assertThat(row.getSortOrder()).isEqualTo(1);
        });
        verify(runs, never()).markStale();
    }

    @Test
    void activateRejectsWeightSumOutsideEpsilon() {
        ScoringModelEntity model = draftModel();
        when(models.findLockedById(MODEL_ID)).thenReturn(Optional.of(model));
        when(weights.findByIdModelIdOrderBySortOrderAsc(MODEL_ID)).thenReturn(List.of(
                weight(CRITERION_ID, "0.500002"),
                weight(OTHER_CRITERION_ID, "0.5")));

        assertThatThrownBy(() -> service.activateModel(MODEL_ID, ACTOR_ID))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException error = (DomainException) ex;
                    assertThat(error.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(error.getCode()).isEqualTo("WEIGHTS_NOT_NORMALIZED");
                });
        assertThat(model.getStatus()).isEqualTo("DRAFT");
        verify(runs, never()).markStale();
        verify(models, never()).lockOtherActiveByCode(any(), any());
    }

    @Test
    void activateWithinEpsilonRetiresPreviousVersionAndMarksRunsStale() {
        ScoringModelEntity model = draftModel();
        ScoringModelEntity previous = draftModel();
        previous.setId(UUID.fromString("00000000-0000-4000-8000-000000000501"));
        previous.setStatus("ACTIVE");
        when(models.findLockedById(MODEL_ID)).thenReturn(Optional.of(model));
        when(weights.findByIdModelIdOrderBySortOrderAsc(MODEL_ID)).thenReturn(List.of(
                weight(CRITERION_ID, "0.5000005"),
                weight(OTHER_CRITERION_ID, "0.5")));
        when(models.lockOtherActiveByCode("SAW_NEXT", MODEL_ID)).thenReturn(List.of(previous));
        when(models.saveAndFlush(model)).thenReturn(model);
        when(runs.markStale()).thenReturn(2);
        when(queries.getModel(MODEL_ID)).thenReturn(modelResponse("ACTIVE"));

        ScoringModelResponse response = service.activateModel(MODEL_ID, ACTOR_ID);

        assertThat(response.status()).isEqualTo("ACTIVE");
        assertThat(model.getStatus()).isEqualTo("ACTIVE");
        assertThat(model.getActivatedAt()).isNotNull();
        assertThat(previous.getStatus()).isEqualTo("RETIRED");
        verify(runs).markStale();
        verify(notifier).modelActivated(ACTOR_ID, MODEL_ID, "SAW_NEXT", 2);
    }

    @Test
    void activateOfActiveModelDoesNotMarkRunsAgain() {
        ScoringModelEntity model = draftModel();
        model.setStatus("ACTIVE");
        when(models.findLockedById(MODEL_ID)).thenReturn(Optional.of(model));
        when(queries.getModel(MODEL_ID)).thenReturn(modelResponse("ACTIVE"));

        service.activateModel(MODEL_ID, ACTOR_ID);

        verify(runs, never()).markStale();
        verify(weights, never()).findByIdModelIdOrderBySortOrderAsc(any());
    }

    private static CriterionWriteRequest criterion(String code, String direction, boolean mandatory) {
        return new CriterionWriteRequest(
                code, code, null, "RATING", null, direction, "MANUAL", "MIN_MAX", mandatory, null, null);
    }

    private static CriterionEntity criterionEntity(UUID id, String direction, boolean mandatory) {
        CriterionEntity entity = new CriterionEntity();
        entity.setId(id);
        entity.setCode("STRATEGIC_FIT");
        entity.setDirection(direction);
        entity.setMandatory(mandatory);
        entity.setActive(true);
        return entity;
    }

    private static ScoringModelEntity draftModel() {
        ScoringModelEntity model = new ScoringModelEntity();
        model.setId(MODEL_ID);
        model.setCode("SAW_NEXT");
        model.setName("Next");
        model.setVersionNo(2);
        model.setStatus("DRAFT");
        model.setMethod("SAW");
        model.setMissingPolicy("REJECT_PROJECT");
        model.setCreatedBy(ACTOR_ID);
        return model;
    }

    private static ModelWeightEntity weight(UUID criterionId, String value) {
        ModelWeightEntity entity = new ModelWeightEntity();
        entity.setId(new ModelWeightId(MODEL_ID, criterionId));
        entity.setWeight(new BigDecimal(value));
        entity.setSortOrder(1);
        return entity;
    }

    private static ScoringModelResponse modelResponse(String status) {
        return new ScoringModelResponse(
                MODEL_ID,
                "SAW_NEXT",
                "Next",
                null,
                2,
                status,
                "SAW",
                "REJECT_PROJECT",
                ACTOR_ID,
                null,
                List.of());
    }
}
