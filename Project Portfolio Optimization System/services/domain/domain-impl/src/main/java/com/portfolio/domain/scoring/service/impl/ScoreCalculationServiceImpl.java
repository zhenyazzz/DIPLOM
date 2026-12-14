package com.portfolio.domain.scoring.service.impl;

import com.portfolio.contracts.calc.SawAlternative;
import com.portfolio.contracts.calc.SawCriterion;
import com.portfolio.contracts.calc.SawRequest;
import com.portfolio.contracts.calc.SawResponse;
import com.portfolio.contracts.calc.SawScore;
import com.portfolio.domain.api.scoring.dto.CalculateScoresRequest;
import com.portfolio.domain.api.scoring.dto.ProjectScoreResponse;
import com.portfolio.domain.integration.CalcClient;
import com.portfolio.domain.project.repository.ProjectRepository;
import com.portfolio.domain.scoring.entity.AssessmentEntity;
import com.portfolio.domain.scoring.entity.CriterionContributionDocument;
import com.portfolio.domain.scoring.entity.CriterionEntity;
import com.portfolio.domain.scoring.entity.ModelWeightEntity;
import com.portfolio.domain.scoring.entity.ProjectScoreEntity;
import com.portfolio.domain.scoring.entity.ScoringModelEntity;
import com.portfolio.domain.scoring.repository.AssessmentRepository;
import com.portfolio.domain.scoring.repository.CriterionRepository;
import com.portfolio.domain.scoring.repository.ModelWeightRepository;
import com.portfolio.domain.scoring.repository.ProjectScoreRepository;
import com.portfolio.domain.scoring.repository.ScoringModelRepository;
import com.portfolio.domain.scoring.service.ScoreCalculationService;
import com.portfolio.domain.scoring.support.AssessmentStatuses;
import com.portfolio.domain.scoring.support.MinMaxNormalization;
import com.portfolio.domain.scoring.support.ScoreFingerprint;
import com.portfolio.domain.scoring.support.ScoreMappings;
import com.portfolio.common.security.trace.ScenarioLog;
import com.portfolio.domain.scoring.support.ScoringExceptions;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ScoreCalculationServiceImpl implements ScoreCalculationService {

    private static final String METHOD_SAW = "SAW";
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String POLICY_REJECT = "REJECT_PROJECT";
    private static final BigDecimal WEIGHT_TOLERANCE = new BigDecimal("0.000001");

    private final ScoringModelRepository models;
    private final ModelWeightRepository weights;
    private final CriterionRepository criteria;
    private final AssessmentRepository assessments;
    private final ProjectRepository projects;
    private final ProjectScoreRepository scores;
    private final CalcClient calcClient;

    @Transactional
    public List<ProjectScoreResponse> calculate(CalculateScoresRequest request) {
        if (request == null || request.modelId() == null) {
            throw ScoringExceptions.badRequest("MODEL_REQUIRED", "Scoring model is required");
        }
        ScoringModelEntity model = models.findLockedById(request.modelId())
                .orElseThrow(() -> ScoringExceptions.notFound("Scoring model not found"));
        if (!METHOD_SAW.equals(model.getMethod())) {
            throw ScoringExceptions.badRequest("UNSUPPORTED_SCORING_METHOD", "Only SAW models can be calculated");
        }
        if (!STATUS_ACTIVE.equals(model.getStatus())) {
            throw ScoringExceptions.badRequest("MODEL_NOT_ACTIVE", "Scoring model must be ACTIVE");
        }
        if (!POLICY_REJECT.equals(model.getMissingPolicy())) {
            throw ScoringExceptions.badRequest(
                    "UNSUPPORTED_MISSING_POLICY", "Only REJECT_PROJECT is supported");
        }

        List<WeightLine> lines = loadLines(model.getId());
        assertWeightsSumToOne(lines);
        List<UUID> targets = resolveProjects(request, model.getId());
        Map<UUID, Map<UUID, AssessmentEntity>> byProject = loadUsableAssessments(model.getId(), targets);

        List<UUID> complete = new ArrayList<>();
        for (UUID projectId : targets) {
            if (isComplete(lines, byProject.getOrDefault(projectId, Map.of()))) {
                complete.add(projectId);
            }
        }
        if (complete.isEmpty()) {
            throw ScoringExceptions.badRequest(
                    "ASSESSMENT_INCOMPLETE",
                    "No project has a submitted or accepted value for every required criterion");
        }
        complete.sort(Comparator.naturalOrder());
        lines = linesUsed(lines, complete, byProject);

        ScenarioLog.step(log, "score-calculation", "calc-request", "model=" + model.getId() + " projects=" + complete.size());
        SawResponse response = score(buildRequest(lines, complete, byProject));
        Map<UUID, SawScore> byId = indexScores(response);
        List<List<BigDecimal>> normalized = MinMaxNormalization.normalize(rawMatrix(lines, complete, byProject), directions(lines));

        List<ProjectScoreResponse> saved = new ArrayList<>();
        for (int index = 0; index < complete.size(); index++) {
            UUID projectId = complete.get(index);
            SawScore row = byId.get(projectId);
            if (row == null) {
                throw ScoringExceptions.badGateway(
                        "CALC_RESPONSE_INVALID", "Calc did not return a score for the project");
            }
            saved.add(persist(model, projectId, lines, byProject.get(projectId), normalized.get(index), row));
        }
        saved.sort(Comparator.comparing(ProjectScoreResponse::totalScore)
                .reversed()
                .thenComparing(ProjectScoreResponse::projectId));
        ScenarioLog.step(log, "score-calculation", "persist-scores", "saved=" + saved.size());
        return saved;
    }

    private SawResponse score(SawRequest request) {
        SawResponse response = calcClient.score(request);
        if (response == null) {
            throw ScoringExceptions.badGateway("CALC_RESPONSE_INVALID", "Calc returned an empty response");
        }
        return response;
    }

    private List<WeightLine> loadLines(UUID modelId) {
        List<ModelWeightEntity> weightRows = new ArrayList<>(weights.findByIdModelIdOrderBySortOrderAsc(modelId));
        if (weightRows.isEmpty()) {
            throw ScoringExceptions.badRequest("MODEL_HAS_NO_WEIGHTS", "Scoring model has no weights");
        }
        weightRows.sort(Comparator.comparingInt(ModelWeightEntity::getSortOrder)
                .thenComparing(weight -> weight.getId().getCriterionId()));
        Map<UUID, CriterionEntity> criterionById = criteria.findAllById(weightRows.stream()
                        .map(weight -> weight.getId().getCriterionId())
                        .toList())
                .stream()
                .collect(Collectors.toMap(CriterionEntity::getId, Function.identity()));
        List<WeightLine> lines = new ArrayList<>();
        for (ModelWeightEntity weight : weightRows) {
            CriterionEntity criterion = criterionById.get(weight.getId().getCriterionId());
            if (criterion == null || weight.getWeight() == null || criterion.getDirection() == null
                    || criterion.getCode() == null || criterion.getCode().isBlank()) {
                throw ScoringExceptions.badRequest("INCONSISTENT_MODEL", "Weight refers to a missing criterion");
            }
            String direction = criterion.getDirection().trim().toUpperCase(Locale.ROOT);
            if (!"MAX".equals(direction) && !"MIN".equals(direction)) {
                throw ScoringExceptions.badRequest("INCONSISTENT_MODEL", "Criterion direction must be MAX or MIN");
            }
            lines.add(new WeightLine(
                    criterion.getId(), criterion.getCode(), direction, weight.getWeight(), criterion.isMandatory()));
        }
        return lines;
    }

    private static void assertWeightsSumToOne(List<WeightLine> lines) {
        BigDecimal sum = BigDecimal.ZERO;
        for (WeightLine line : lines) {
            sum = sum.add(line.weight());
        }
        if (sum.subtract(BigDecimal.ONE).abs().compareTo(WEIGHT_TOLERANCE) > 0) {
            throw ScoringExceptions.badRequest("WEIGHTS_NOT_NORMALIZED", "Criterion weights must sum to 1");
        }
    }

    private List<UUID> resolveProjects(CalculateScoresRequest request, UUID modelId) {
        List<UUID> requested = request.projectIds();
        if (requested == null || requested.isEmpty()) {
            List<UUID> fromAssessments = assessments.findDistinctProjectIdsByModelId(modelId);
            if (fromAssessments.isEmpty()) {
                throw ScoringExceptions.badRequest(
                        "ASSESSMENT_INCOMPLETE",
                        "No project has a submitted or accepted value for every required criterion");
            }
            return fromAssessments;
        }
        LinkedHashSet<UUID> unique = new LinkedHashSet<>();
        for (UUID projectId : requested) {
            if (projectId == null) {
                throw ScoringExceptions.badRequest("PROJECT_REQUIRED", "Project id is required");
            }
            if (!projects.existsById(projectId)) {
                throw ScoringExceptions.notFound("Project not found");
            }
            unique.add(projectId);
        }
        return List.copyOf(unique);
    }

    private Map<UUID, Map<UUID, AssessmentEntity>> loadUsableAssessments(UUID modelId, List<UUID> projectIds) {
        List<AssessmentEntity> rows = assessments.findByModelIdAndProjectIdInAndStatusIn(
                modelId, projectIds, List.of(AssessmentStatuses.SUBMITTED, AssessmentStatuses.ACCEPTED));
        Map<UUID, Map<UUID, List<AssessmentEntity>>> grouped = new LinkedHashMap<>();
        for (AssessmentEntity row : rows) {
            grouped.computeIfAbsent(row.getProjectId(), id -> new LinkedHashMap<>())
                    .computeIfAbsent(row.getCriterionId(), id -> new ArrayList<>())
                    .add(row);
        }
        Map<UUID, Map<UUID, AssessmentEntity>> picked = new LinkedHashMap<>();
        grouped.forEach((projectId, byCriterion) -> {
            Map<UUID, AssessmentEntity> chosen = new LinkedHashMap<>();
            byCriterion.forEach((criterionId, list) -> chosen.put(criterionId, prefer(list)));
            picked.put(projectId, chosen);
        });
        return picked;
    }


    private static boolean isComplete(List<WeightLine> lines, Map<UUID, AssessmentEntity> values) {
        boolean mandatorySeen = false;
        for (WeightLine line : lines) {
            if (!line.mandatory()) {
                continue;
            }
            mandatorySeen = true;
            if (!hasValue(values, line.criterionId())) {
                return false;
            }
        }
        if (mandatorySeen) {
            return true;
        }
        for (WeightLine line : lines) {
            if (hasValue(values, line.criterionId())) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasValue(Map<UUID, AssessmentEntity> values, UUID criterionId) {
        AssessmentEntity assessment = values.get(criterionId);
        return assessment != null && assessment.getRawValue() != null;
    }

    private static List<WeightLine> linesUsed(
            List<WeightLine> lines,
            List<UUID> complete,
            Map<UUID, Map<UUID, AssessmentEntity>> byProject) {
        List<WeightLine> present = new ArrayList<>();
        for (WeightLine line : lines) {
            boolean covered = true;
            for (UUID projectId : complete) {
                Map<UUID, AssessmentEntity> values = byProject.getOrDefault(projectId, Map.of());
                if (!hasValue(values, line.criterionId())) {
                    covered = false;
                    break;
                }
            }
            if (covered) {
                present.add(line);
            }
        }
        if (present.isEmpty()) {
            throw ScoringExceptions.badRequest(
                    "ASSESSMENT_INCOMPLETE",
                    "No project has a submitted or accepted value for every required criterion");
        }
        return scaleWeights(present);
    }

    private static List<WeightLine> scaleWeights(List<WeightLine> lines) {
        BigDecimal sum = BigDecimal.ZERO;
        for (WeightLine line : lines) {
            sum = sum.add(line.weight());
        }
        if (sum.subtract(BigDecimal.ONE).abs().compareTo(WEIGHT_TOLERANCE) <= 0) {
            return lines;
        }
        if (sum.signum() <= 0) {
            throw ScoringExceptions.badRequest("WEIGHTS_NOT_NORMALIZED", "Criterion weights must sum to 1");
        }
        List<WeightLine> scaled = new ArrayList<>();
        BigDecimal allocated = BigDecimal.ZERO;
        for (int index = 0; index < lines.size(); index++) {
            WeightLine line = lines.get(index);
            BigDecimal weight;
            if (index == lines.size() - 1) {
                weight = BigDecimal.ONE.subtract(allocated);
            } else {
                weight = line.weight().divide(sum, 8, RoundingMode.HALF_UP);
                allocated = allocated.add(weight);
            }
            if (weight.signum() < 0) {
                throw ScoringExceptions.badRequest("WEIGHTS_NOT_NORMALIZED", "Criterion weights must sum to 1");
            }
            scaled.add(new WeightLine(line.criterionId(), line.code(), line.direction(), weight, line.mandatory()));
        }
        return scaled;
    }

    static AssessmentEntity prefer(List<AssessmentEntity> rows) {
        return rows.stream()
                .max(Comparator
                        .comparing((AssessmentEntity row) -> AssessmentStatuses.ACCEPTED.equals(row.getStatus()))
                        .thenComparing(row -> row.getSubmittedAt() == null ? Instant.EPOCH : row.getSubmittedAt())
                        .thenComparing(row -> row.getUpdatedAt() == null ? Instant.EPOCH : row.getUpdatedAt())
                        .thenComparing(AssessmentEntity::getId, Comparator.nullsFirst(UUID::compareTo)))
                .orElseThrow();
    }

    private static SawRequest buildRequest(
            List<WeightLine> lines,
            List<UUID> complete,
            Map<UUID, Map<UUID, AssessmentEntity>> byProject) {
        SawRequest.Builder builder = SawRequest.newBuilder();
        for (WeightLine line : lines) {
            builder.addCriteria(SawCriterion.newBuilder()
                    .setCode(line.code())
                    .setDirection(line.direction())
                    .setWeight(line.weight().toPlainString())
                    .build());
        }
        for (UUID projectId : complete) {
            Map<UUID, AssessmentEntity> values = byProject.get(projectId);
            SawAlternative.Builder alternative = SawAlternative.newBuilder().setId(projectId.toString());
            for (WeightLine line : lines) {
                alternative.addValues(values.get(line.criterionId()).getRawValue().toPlainString());
            }
            builder.addAlternatives(alternative.build());
        }
        return builder.build();
    }

    private static List<List<BigDecimal>> rawMatrix(
            List<WeightLine> lines,
            List<UUID> complete,
            Map<UUID, Map<UUID, AssessmentEntity>> byProject) {
        List<List<BigDecimal>> matrix = new ArrayList<>();
        for (UUID projectId : complete) {
            Map<UUID, AssessmentEntity> values = byProject.get(projectId);
            List<BigDecimal> row = new ArrayList<>();
            for (WeightLine line : lines) {
                row.add(values.get(line.criterionId()).getRawValue());
            }
            matrix.add(row);
        }
        return matrix;
    }

    private static List<Boolean> directions(List<WeightLine> lines) {
        return lines.stream().map(line -> "MAX".equals(line.direction())).toList();
    }

    private static Map<UUID, SawScore> indexScores(SawResponse response) {
        Map<UUID, SawScore> byId = new LinkedHashMap<>();
        for (SawScore score : response.getScoresList()) {
            UUID id;
            try {
                id = UUID.fromString(score.getId());
            } catch (IllegalArgumentException ex) {
                throw ScoringExceptions.badGateway(
                        "CALC_RESPONSE_INVALID", "Calc returned a score id that is not a UUID");
            }
            if (byId.put(id, score) != null) {
                throw ScoringExceptions.badGateway("CALC_RESPONSE_INVALID", "Calc returned a duplicate score id");
            }
        }
        return byId;
    }

    private ProjectScoreResponse persist(
            ScoringModelEntity model,
            UUID projectId,
            List<WeightLine> lines,
            Map<UUID, AssessmentEntity> values,
            List<BigDecimal> normalized,
            SawScore row) {
        if (row.getContributionsCount() != lines.size() || normalized.size() != lines.size()) {
            throw ScoringExceptions.badGateway(
                    "CALC_RESPONSE_INVALID", "Calc returned a contribution vector that does not match the criteria");
        }
        Map<String, BigDecimal> rawByCode = new LinkedHashMap<>();
        Map<String, BigDecimal> weightByCode = new LinkedHashMap<>();
        Map<String, CriterionContributionDocument> contributions = new LinkedHashMap<>();
        for (int i = 0; i < lines.size(); i++) {
            WeightLine line = lines.get(i);
            BigDecimal raw = values.get(line.criterionId()).getRawValue();
            rawByCode.put(line.code(), raw);
            weightByCode.put(line.code(), line.weight());
            BigDecimal contribution = decimal(row.getContributions(i), "contribution");
            contributions.put(
                    line.code(),
                    new CriterionContributionDocument(raw, normalized.get(i), line.weight(), contribution));
        }
        BigDecimal total = decimal(row.getScore(), "score");
        if (total.signum() < 0) {
            throw ScoringExceptions.badGateway("CALC_RESPONSE_INVALID", "Calc returned a negative score");
        }
        String fingerprint = ScoreFingerprint.of(
                model.getId(), model.getVersionNo(), model.getMissingPolicy(), projectId, weightByCode, rawByCode);

        scores.clearCurrent(projectId, model.getId());
        ProjectScoreEntity entity = scores
                .findByProjectIdAndModelIdAndInputFingerprint(projectId, model.getId(), fingerprint)
                .orElseGet(ProjectScoreEntity::new);
        if (entity.getId() == null) {
            entity.setProjectId(projectId);
            entity.setModelId(model.getId());
            entity.setInputFingerprint(fingerprint);
        }
        entity.setTotalScore(total);
        entity.setCriterionContributions(contributions);
        entity.setCalculatedAt(Instant.now());
        entity.setCurrent(true);
        return ScoreMappings.toResponse(scores.save(entity));
    }

    private static BigDecimal decimal(String raw, String name) {
        if (raw == null || raw.isBlank()) {
            throw ScoringExceptions.badGateway("CALC_RESPONSE_INVALID", "Calc returned an empty " + name);
        }
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException ex) {
            throw ScoringExceptions.badGateway("CALC_RESPONSE_INVALID", "Calc returned a non-decimal " + name);
        }
    }

    private record WeightLine(
            UUID criterionId, String code, String direction, BigDecimal weight, boolean mandatory) {}
}
