package com.portfolio.domain.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.portfolio.contracts.calc.SawAlternative;
import com.portfolio.contracts.calc.SawRequest;
import com.portfolio.contracts.calc.SawResponse;
import com.portfolio.contracts.calc.SawScore;
import com.portfolio.domain.api.scoring.dto.CalculateScoresRequest;
import com.portfolio.domain.api.scoring.dto.ProjectScoreResponse;
import com.portfolio.domain.error.DomainException;
import com.portfolio.domain.integration.CalcClient;
import com.portfolio.domain.project.repository.ProjectRepository;
import com.portfolio.domain.scoring.entity.AssessmentEntity;
import com.portfolio.domain.scoring.entity.CriterionEntity;
import com.portfolio.domain.scoring.entity.ModelWeightEntity;
import com.portfolio.domain.scoring.entity.ModelWeightId;
import com.portfolio.domain.scoring.entity.ProjectScoreEntity;
import com.portfolio.domain.scoring.entity.ScoringModelEntity;
import com.portfolio.domain.scoring.repository.AssessmentRepository;
import com.portfolio.domain.scoring.repository.CriterionRepository;
import com.portfolio.domain.scoring.repository.ModelWeightRepository;
import com.portfolio.domain.scoring.repository.ProjectScoreRepository;
import com.portfolio.domain.scoring.repository.ScoringModelRepository;
import com.portfolio.domain.scoring.service.ScoreCalculationService;
import com.portfolio.domain.scoring.service.impl.ScoreCalculationServiceImpl;
import com.portfolio.domain.scoring.support.AssessmentStatuses;
import com.portfolio.domain.scoring.support.ScoreFingerprint;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class ScoreCalculationServiceTest {

    private static final UUID MODEL_ID = UUID.fromString("00000000-0000-4000-8000-000000000501");
    private static final UUID PROJECT_A = UUID.fromString("00000000-0000-4000-8000-000000000601");
    private static final UUID PROJECT_B = UUID.fromString("00000000-0000-4000-8000-000000000602");
    private static final UUID RISK_ID = UUID.fromString("00000000-0000-4000-8000-000000000403");
    private static final UUID FIT_ID = UUID.fromString("00000000-0000-4000-8000-000000000401");
    private static final UUID SCORE_ID = UUID.fromString("00000000-0000-4000-8000-000000000701");

    @Mock
    private ScoringModelRepository models;

    @Mock
    private ModelWeightRepository weights;

    @Mock
    private CriterionRepository criteria;

    @Mock
    private AssessmentRepository assessments;

    @Mock
    private ProjectRepository projects;

    @Mock
    private ProjectScoreRepository scores;

    @Mock
    private CalcClient calcClient;

    private ScoreCalculationService service;

    @BeforeEach
    void setUp() {
        service = new ScoreCalculationServiceImpl(models, weights, criteria, assessments, projects, scores, calcClient);
    }

    @Test
    void assemblesSawRequestAndPersistsCurrentScoreForCompleteProjectsOnly() {
        stubActiveModel();
        stubWeightsAndCriteria();
        when(projects.existsById(any())).thenReturn(true);
        when(assessments.findByModelIdAndProjectIdInAndStatusIn(eq(MODEL_ID), any(), any()))
                .thenReturn(List.of(
                        assessment(PROJECT_A, RISK_ID, "3", AssessmentStatuses.SUBMITTED, Instant.parse("2026-03-01T00:00:00Z")),
                        assessment(PROJECT_A, RISK_ID, "9", AssessmentStatuses.ACCEPTED, Instant.parse("2026-01-01T00:00:00Z")),
                        assessment(PROJECT_A, FIT_ID, "8", AssessmentStatuses.SUBMITTED, Instant.parse("2026-02-01T00:00:00Z"))));
        when(calcClient.score(any())).thenAnswer(invocation -> sawResponse(invocation.getArgument(0)));
        when(scores.findByProjectIdAndModelIdAndInputFingerprint(eq(PROJECT_A), eq(MODEL_ID), any()))
                .thenReturn(Optional.empty());
        when(scores.save(any(ProjectScoreEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        List<ProjectScoreResponse> result = service.calculate(
                new CalculateScoresRequest(MODEL_ID, List.of(PROJECT_A, PROJECT_B)));

        ArgumentCaptor<SawRequest> sent = ArgumentCaptor.forClass(SawRequest.class);
        verify(calcClient).score(sent.capture());
        SawRequest request = sent.getValue();
        assertThat(request.getCriteriaCount()).isEqualTo(2);
        assertThat(request.getCriteria(0).getCode()).isEqualTo("RISK");
        assertThat(request.getCriteria(0).getDirection()).isEqualTo("MIN");
        assertThat(request.getCriteria(0).getWeight()).isEqualTo("0.40");
        assertThat(request.getCriteria(1).getCode()).isEqualTo("STRATEGIC_FIT");
        assertThat(request.getCriteria(1).getDirection()).isEqualTo("MAX");
        assertThat(request.getCriteria(1).getWeight()).isEqualTo("0.60");
        assertThat(request.getAlternativesCount()).isEqualTo(1);
        assertThat(request.getAlternatives(0).getId()).isEqualTo(PROJECT_A.toString());
        assertThat(request.getAlternatives(0).getValuesList()).containsExactly("9", "8");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<String>> statuses = ArgumentCaptor.forClass(Collection.class);
        verify(assessments).findByModelIdAndProjectIdInAndStatusIn(eq(MODEL_ID), any(), statuses.capture());
        assertThat(statuses.getValue()).containsExactly(AssessmentStatuses.SUBMITTED, AssessmentStatuses.ACCEPTED);

        ArgumentCaptor<ProjectScoreEntity> stored = ArgumentCaptor.forClass(ProjectScoreEntity.class);
        verify(scores).save(stored.capture());
        ProjectScoreEntity entity = stored.getValue();
        assertThat(entity.isCurrent()).isTrue();
        assertThat(entity.getProjectId()).isEqualTo(PROJECT_A);
        assertThat(entity.getModelId()).isEqualTo(MODEL_ID);
        assertThat(entity.getTotalScore()).isEqualByComparingTo("0.75");
        assertThat(entity.getInputFingerprint()).isEqualTo(ScoreFingerprint.of(
                MODEL_ID,
                1,
                "REJECT_PROJECT",
                PROJECT_A,
                Map.of("RISK", new BigDecimal("0.40"), "STRATEGIC_FIT", new BigDecimal("0.60")),
                Map.of("RISK", new BigDecimal("9"), "STRATEGIC_FIT", new BigDecimal("8"))));
        assertThat(entity.getInputFingerprint()).hasSize(64);
        assertThat(entity.getCriterionContributions()).containsKeys("RISK", "STRATEGIC_FIT");
        assertThat(entity.getCriterionContributions().get("RISK").getNormalized()).isEqualByComparingTo("1");
        assertThat(entity.getCriterionContributions().get("RISK").getRaw()).isEqualByComparingTo("9");
        assertThat(entity.getCriterionContributions().get("RISK").getContribution()).isEqualByComparingTo("0.25");
        InOrder order = inOrder(scores);
        order.verify(scores).clearCurrent(PROJECT_A, MODEL_ID);
        order.verify(scores).save(entity);
        verify(scores, never()).clearCurrent(eq(PROJECT_B), any());

        assertThat(result).hasSize(1);
        assertThat(result.get(0).current()).isTrue();
        assertThat(result.get(0).totalScore()).isEqualByComparingTo("0.75");
    }

    @Test
    void recalculationReusesFingerprintAndMarksItCurrent() {
        stubActiveModel();
        stubWeightsAndCriteria();
        when(projects.existsById(PROJECT_A)).thenReturn(true);
        when(assessments.findByModelIdAndProjectIdInAndStatusIn(eq(MODEL_ID), any(), any()))
                .thenReturn(List.of(
                        assessment(PROJECT_A, RISK_ID, "9", AssessmentStatuses.SUBMITTED, Instant.parse("2026-01-01T00:00:00Z")),
                        assessment(PROJECT_A, FIT_ID, "8", AssessmentStatuses.SUBMITTED, Instant.parse("2026-01-01T00:00:00Z"))));
        when(calcClient.score(any())).thenAnswer(invocation -> sawResponse(invocation.getArgument(0)));
        ProjectScoreEntity existing = new ProjectScoreEntity();
        existing.setId(SCORE_ID);
        existing.setProjectId(PROJECT_A);
        existing.setModelId(MODEL_ID);
        existing.setCurrent(false);
        when(scores.findByProjectIdAndModelIdAndInputFingerprint(eq(PROJECT_A), eq(MODEL_ID), any()))
                .thenReturn(Optional.of(existing));
        when(scores.save(any(ProjectScoreEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        List<ProjectScoreResponse> result = service.calculate(
                new CalculateScoresRequest(MODEL_ID, List.of(PROJECT_A)));

        verify(scores).clearCurrent(PROJECT_A, MODEL_ID);
        assertThat(result).singleElement().satisfies(score -> {
            assertThat(score.id()).isEqualTo(SCORE_ID);
            assertThat(score.current()).isTrue();
        });
        assertThat(existing.isCurrent()).isTrue();
        assertThat(existing.getTotalScore()).isEqualByComparingTo("0.75");
    }

    @Test
    void rejectProjectWhenNoProjectIsComplete() {
        stubActiveModel();
        stubWeightsAndCriteria();
        when(projects.existsById(any())).thenReturn(true);
        when(assessments.findByModelIdAndProjectIdInAndStatusIn(eq(MODEL_ID), any(), any()))
                .thenReturn(List.of(assessment(
                        PROJECT_A, RISK_ID, "9", AssessmentStatuses.SUBMITTED, Instant.parse("2026-01-01T00:00:00Z"))));

        assertThatThrownBy(() -> service.calculate(new CalculateScoresRequest(MODEL_ID, List.of(PROJECT_A, PROJECT_B))))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException error = (DomainException) ex;
                    assertThat(error.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(error.getCode()).isEqualTo("ASSESSMENT_INCOMPLETE");
                });
        verify(calcClient, never()).score(any());
        verify(scores, never()).save(any());
        verify(scores, never()).clearCurrent(any(), any());
    }

    @Test
    void missingMandatoryAssessmentExcludesOnlyThatProject() {
        stubActiveModel();
        ModelWeightEntity risk = weight(RISK_ID, "0.40", 1);
        ModelWeightEntity fit = weight(FIT_ID, "0.60", 2);
        when(weights.findByIdModelIdOrderBySortOrderAsc(MODEL_ID)).thenReturn(List.of(risk, fit));
        when(criteria.findAllById(any())).thenReturn(List.of(
                criterion(RISK_ID, "RISK", "MIN", true),
                criterion(FIT_ID, "STRATEGIC_FIT", "MAX", false)));
        when(projects.existsById(any())).thenReturn(true);
        when(assessments.findByModelIdAndProjectIdInAndStatusIn(eq(MODEL_ID), any(), any()))
                .thenReturn(List.of(
                        assessment(PROJECT_A, RISK_ID, "9", AssessmentStatuses.SUBMITTED, Instant.parse("2026-01-01T00:00:00Z")),
                        assessment(PROJECT_A, FIT_ID, "4", AssessmentStatuses.SUBMITTED, Instant.parse("2026-01-01T00:00:00Z")),
                        assessment(PROJECT_B, FIT_ID, "8", AssessmentStatuses.SUBMITTED, Instant.parse("2026-01-01T00:00:00Z"))));
        when(calcClient.score(any())).thenAnswer(invocation -> scoredLikeRequest(invocation.getArgument(0)));
        when(scores.findByProjectIdAndModelIdAndInputFingerprint(any(), eq(MODEL_ID), any())).thenReturn(Optional.empty());
        when(scores.save(any(ProjectScoreEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        List<ProjectScoreResponse> result = service.calculate(
                new CalculateScoresRequest(MODEL_ID, List.of(PROJECT_A, PROJECT_B)));

        ArgumentCaptor<SawRequest> sent = ArgumentCaptor.forClass(SawRequest.class);
        verify(calcClient).score(sent.capture());
        SawRequest request = sent.getValue();
        assertThat(request.getAlternativesCount()).isEqualTo(1);
        assertThat(request.getAlternatives(0).getId()).isEqualTo(PROJECT_A.toString());
        assertThat(request.getAlternatives(0).getValuesList()).containsExactly("9", "4");
        assertThat(request.getCriteriaCount()).isEqualTo(2);
        assertThat(sumWeights(request)).isEqualByComparingTo("1");
        assertThat(result).singleElement().satisfies(score -> assertThat(score.projectId()).isEqualTo(PROJECT_A));
        verify(scores, never()).clearCurrent(eq(PROJECT_B), any());
    }

    @Test
    void missingOptionalAssessmentDoesNotExcludeProjectOrSubstituteZero() {
        stubActiveModel();
        ModelWeightEntity risk = weight(RISK_ID, "0.40", 1);
        ModelWeightEntity fit = weight(FIT_ID, "0.60", 2);
        when(weights.findByIdModelIdOrderBySortOrderAsc(MODEL_ID)).thenReturn(List.of(risk, fit));
        when(criteria.findAllById(any())).thenReturn(List.of(
                criterion(RISK_ID, "RISK", "MIN", true),
                criterion(FIT_ID, "STRATEGIC_FIT", "MAX", false)));
        when(projects.existsById(any())).thenReturn(true);
        when(assessments.findByModelIdAndProjectIdInAndStatusIn(eq(MODEL_ID), any(), any()))
                .thenReturn(List.of(
                        assessment(PROJECT_A, RISK_ID, "9", AssessmentStatuses.SUBMITTED, Instant.parse("2026-01-01T00:00:00Z")),
                        assessment(PROJECT_B, RISK_ID, "3", AssessmentStatuses.ACCEPTED, Instant.parse("2026-01-02T00:00:00Z"))));
        when(calcClient.score(any())).thenAnswer(invocation -> scoredLikeRequest(invocation.getArgument(0)));
        when(scores.findByProjectIdAndModelIdAndInputFingerprint(any(), eq(MODEL_ID), any())).thenReturn(Optional.empty());
        when(scores.save(any(ProjectScoreEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        List<ProjectScoreResponse> result = service.calculate(
                new CalculateScoresRequest(MODEL_ID, List.of(PROJECT_A, PROJECT_B)));

        ArgumentCaptor<SawRequest> sent = ArgumentCaptor.forClass(SawRequest.class);
        verify(calcClient).score(sent.capture());
        SawRequest request = sent.getValue();
        assertThat(request.getCriteriaCount()).isEqualTo(1);
        assertThat(request.getCriteria(0).getCode()).isEqualTo("RISK");
        assertThat(request.getCriteria(0).getWeight()).isEqualTo("1");
        assertThat(request.getAlternativesCount()).isEqualTo(2);
        assertThat(request.getAlternatives(0).getValuesList()).containsExactly("9");
        assertThat(request.getAlternatives(1).getValuesList()).containsExactly("3");
        assertThat(result).extracting(ProjectScoreResponse::projectId).containsExactly(PROJECT_A, PROJECT_B);
    }

    @Test
    void inactiveModelIsRejectedBeforeCalc() {
        ScoringModelEntity model = activeModel();
        model.setStatus("DRAFT");
        when(models.findLockedById(MODEL_ID)).thenReturn(Optional.of(model));

        assertThatThrownBy(() -> service.calculate(new CalculateScoresRequest(MODEL_ID, List.of(PROJECT_A))))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getCode())
                .isEqualTo("MODEL_NOT_ACTIVE");
        verify(calcClient, never()).score(any());
    }

    @Test
    void fingerprintIsStableAcrossOrderAndScaleAndIncludesWeights() {
        Map<String, BigDecimal> weights = Map.of(
                "RISK", new BigDecimal("0.40"),
                "STRATEGIC_FIT", new BigDecimal("0.60000000"));
        Map<String, BigDecimal> left = new LinkedHashMap<>();
        left.put("RISK", new BigDecimal("9.000000"));
        left.put("STRATEGIC_FIT", new BigDecimal("8"));
        Map<String, BigDecimal> right = new LinkedHashMap<>();
        right.put("STRATEGIC_FIT", new BigDecimal("8.0"));
        right.put("RISK", new BigDecimal("9"));

        String payload = ScoreFingerprint.payload(MODEL_ID, 1, "REJECT_PROJECT", PROJECT_A, weights, left);
        assertThat(payload).isEqualTo(
                "model=00000000-0000-4000-8000-000000000501|version=1|policy=REJECT_PROJECT"
                        + "|project=00000000-0000-4000-8000-000000000601"
                        + "|w:RISK=0.4|w:STRATEGIC_FIT=0.6|v:RISK=9|v:STRATEGIC_FIT=8");
        assertThat(ScoreFingerprint.of(MODEL_ID, 1, "REJECT_PROJECT", PROJECT_A, weights, left))
                .isEqualTo(ScoreFingerprint.of(MODEL_ID, 1, "REJECT_PROJECT", PROJECT_A, weights, right))
                .hasSize(64);
        assertThat(ScoreFingerprint.of(MODEL_ID, 2, "REJECT_PROJECT", PROJECT_A, weights, left))
                .isNotEqualTo(ScoreFingerprint.of(MODEL_ID, 1, "REJECT_PROJECT", PROJECT_A, weights, left));
        assertThat(ScoreFingerprint.of(
                        MODEL_ID,
                        1,
                        "REJECT_PROJECT",
                        PROJECT_A,
                        Map.of("RISK", new BigDecimal("0.50"), "STRATEGIC_FIT", new BigDecimal("0.50")),
                        left))
                .isNotEqualTo(ScoreFingerprint.of(MODEL_ID, 1, "REJECT_PROJECT", PROJECT_A, weights, left));
    }

    @Test
    void weightsThatDoNotSumToOneAreRejectedBeforeCalc() {
        stubActiveModel();
        ModelWeightEntity risk = weight(RISK_ID, "0.40", 1);
        ModelWeightEntity fit = weight(FIT_ID, "0.40", 2);
        when(weights.findByIdModelIdOrderBySortOrderAsc(MODEL_ID)).thenReturn(List.of(risk, fit));
        when(criteria.findAllById(any())).thenReturn(List.of(
                criterion(RISK_ID, "RISK", "MIN", true),
                criterion(FIT_ID, "STRATEGIC_FIT", "MAX", true)));

        assertThatThrownBy(() -> service.calculate(new CalculateScoresRequest(MODEL_ID, List.of(PROJECT_A))))
                .isInstanceOf(DomainException.class)
                .extracting(ex -> ((DomainException) ex).getCode())
                .isEqualTo("WEIGHTS_NOT_NORMALIZED");
        verify(calcClient, never()).score(any());
    }

    @Test
    void calcInvalidArgumentBecomesBadRequest() {
        stubActiveModel();
        stubWeightsAndCriteria();
        when(projects.existsById(PROJECT_A)).thenReturn(true);
        when(assessments.findByModelIdAndProjectIdInAndStatusIn(eq(MODEL_ID), any(), any()))
                .thenReturn(List.of(
                        assessment(PROJECT_A, RISK_ID, "9", AssessmentStatuses.SUBMITTED, Instant.parse("2026-01-01T00:00:00Z")),
                        assessment(PROJECT_A, FIT_ID, "8", AssessmentStatuses.SUBMITTED, Instant.parse("2026-01-01T00:00:00Z"))));
        when(calcClient.score(any())).thenThrow(
                new DomainException(HttpStatus.BAD_REQUEST, "CALC_REJECTED", "Weights must sum to 1"));

        assertThatThrownBy(() -> service.calculate(new CalculateScoresRequest(MODEL_ID, List.of(PROJECT_A))))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException error = (DomainException) ex;
                    assertThat(error.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(error.getCode()).isEqualTo("CALC_REJECTED");
                    assertThat(error.getMessage()).contains("Weights must sum to 1");
                });
        verify(scores, never()).save(any());
    }

    @Test
    void missingContributionVectorIsNotFilledWithZero() {
        stubActiveModel();
        stubWeightsAndCriteria();
        when(projects.existsById(PROJECT_A)).thenReturn(true);
        when(assessments.findByModelIdAndProjectIdInAndStatusIn(eq(MODEL_ID), any(), any()))
                .thenReturn(List.of(
                        assessment(PROJECT_A, RISK_ID, "9", AssessmentStatuses.SUBMITTED, Instant.parse("2026-01-01T00:00:00Z")),
                        assessment(PROJECT_A, FIT_ID, "8", AssessmentStatuses.SUBMITTED, Instant.parse("2026-01-01T00:00:00Z"))));
        when(calcClient.score(any())).thenReturn(SawResponse.newBuilder()
                .addScores(SawScore.newBuilder().setId(PROJECT_A.toString()).setScore("0.75").build())
                .build());

        assertThatThrownBy(() -> service.calculate(new CalculateScoresRequest(MODEL_ID, List.of(PROJECT_A))))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException error = (DomainException) ex;
                    assertThat(error.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(error.getCode()).isEqualTo("CALC_RESPONSE_INVALID");
                });
        verify(scores, never()).clearCurrent(any(), any());
        verify(scores, never()).save(any());
    }

    @Test
    void normalizedTermUsesCohortMinMax() {
        stubActiveModel();
        stubWeightsAndCriteria();
        when(projects.existsById(any())).thenReturn(true);
        when(assessments.findByModelIdAndProjectIdInAndStatusIn(eq(MODEL_ID), any(), any()))
                .thenReturn(List.of(
                        assessment(PROJECT_A, RISK_ID, "1", AssessmentStatuses.ACCEPTED, Instant.parse("2026-01-01T00:00:00Z")),
                        assessment(PROJECT_A, FIT_ID, "10", AssessmentStatuses.ACCEPTED, Instant.parse("2026-01-01T00:00:00Z")),
                        assessment(PROJECT_B, RISK_ID, "5", AssessmentStatuses.SUBMITTED, Instant.parse("2026-01-01T00:00:00Z")),
                        assessment(PROJECT_B, FIT_ID, "0", AssessmentStatuses.SUBMITTED, Instant.parse("2026-01-01T00:00:00Z"))));
        when(calcClient.score(any())).thenAnswer(invocation -> sawResponse(invocation.getArgument(0)));
        when(scores.findByProjectIdAndModelIdAndInputFingerprint(any(), eq(MODEL_ID), any())).thenReturn(Optional.empty());
        when(scores.save(any(ProjectScoreEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.calculate(new CalculateScoresRequest(MODEL_ID, List.of(PROJECT_B, PROJECT_A)));

        ArgumentCaptor<ProjectScoreEntity> stored = ArgumentCaptor.forClass(ProjectScoreEntity.class);
        verify(scores, times(2)).save(stored.capture());
        ProjectScoreEntity first = stored.getAllValues().get(0);
        ProjectScoreEntity second = stored.getAllValues().get(1);
        assertThat(first.getProjectId()).isEqualTo(PROJECT_A);
        assertThat(first.getCriterionContributions().get("RISK").getNormalized()).isEqualByComparingTo("1");
        assertThat(first.getCriterionContributions().get("STRATEGIC_FIT").getNormalized()).isEqualByComparingTo("1");
        assertThat(second.getProjectId()).isEqualTo(PROJECT_B);
        assertThat(second.getCriterionContributions().get("RISK").getNormalized()).isEqualByComparingTo("0");
        assertThat(second.getCriterionContributions().get("STRATEGIC_FIT").getNormalized()).isEqualByComparingTo("0");
        verify(scores).clearCurrent(PROJECT_A, MODEL_ID);
        verify(scores).clearCurrent(PROJECT_B, MODEL_ID);
    }

    private void stubActiveModel() {
        when(models.findLockedById(MODEL_ID)).thenReturn(Optional.of(activeModel()));
    }

    private void stubWeightsAndCriteria() {
        ModelWeightEntity risk = weight(RISK_ID, "0.40", 1);
        ModelWeightEntity fit = weight(FIT_ID, "0.60", 2);
        when(weights.findByIdModelIdOrderBySortOrderAsc(MODEL_ID)).thenReturn(List.of(fit, risk));
        when(criteria.findAllById(any())).thenReturn(List.of(
                criterion(RISK_ID, "RISK", "MIN", true),
                criterion(FIT_ID, "STRATEGIC_FIT", "MAX", true)));
    }

    private static ScoringModelEntity activeModel() {
        ScoringModelEntity model = new ScoringModelEntity();
        model.setId(MODEL_ID);
        model.setVersionNo(1);
        model.setMethod("SAW");
        model.setStatus("ACTIVE");
        model.setMissingPolicy("REJECT_PROJECT");
        return model;
    }

    private static ModelWeightEntity weight(UUID criterionId, String weight, int sortOrder) {
        ModelWeightEntity entity = new ModelWeightEntity();
        entity.setId(new ModelWeightId(MODEL_ID, criterionId));
        entity.setWeight(new BigDecimal(weight));
        entity.setSortOrder(sortOrder);
        return entity;
    }

    private static CriterionEntity criterion(UUID id, String code, String direction, boolean mandatory) {
        CriterionEntity entity = new CriterionEntity();
        entity.setId(id);
        entity.setCode(code);
        entity.setDirection(direction);
        entity.setMandatory(mandatory);
        entity.setActive(true);
        return entity;
    }

    private static AssessmentEntity assessment(
            UUID projectId, UUID criterionId, String raw, String status, Instant submittedAt) {
        AssessmentEntity entity = new AssessmentEntity();
        entity.setId(UUID.randomUUID());
        entity.setProjectId(projectId);
        entity.setModelId(MODEL_ID);
        entity.setCriterionId(criterionId);
        entity.setRawValue(new BigDecimal(raw));
        entity.setStatus(status);
        entity.setSubmittedAt(submittedAt);
        entity.setUpdatedAt(submittedAt);
        return entity;
    }

    private static BigDecimal sumWeights(SawRequest request) {
        BigDecimal sum = BigDecimal.ZERO;
        for (int index = 0; index < request.getCriteriaCount(); index++) {
            sum = sum.add(new BigDecimal(request.getCriteria(index).getWeight()));
        }
        return sum;
    }

    private static SawResponse scoredLikeRequest(SawRequest request) {
        SawResponse.Builder builder = SawResponse.newBuilder();
        for (SawAlternative alternative : request.getAlternativesList()) {
            SawScore.Builder score = SawScore.newBuilder().setId(alternative.getId()).setScore("1");
            for (int index = 0; index < request.getCriteriaCount(); index++) {
                score.addContributions("1");
            }
            builder.addScores(score.build());
        }
        return builder.build();
    }

    private static SawResponse sawResponse(SawRequest request) {
        SawResponse.Builder builder = SawResponse.newBuilder();
        for (SawAlternative alternative : request.getAlternativesList()) {
            builder.addScores(SawScore.newBuilder()
                    .setId(alternative.getId())
                    .setScore("0.75")
                    .addContributions("0.25")
                    .addContributions("0.50")
                    .build());
        }
        return builder.build();
    }
}
