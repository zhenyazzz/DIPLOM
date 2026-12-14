package com.portfolio.domain.scoring.service.impl;

import com.portfolio.domain.api.scoring.dto.CriterionResponse;
import com.portfolio.domain.api.scoring.dto.ModelWeightResponse;
import com.portfolio.domain.api.scoring.dto.ProjectScoreResponse;
import com.portfolio.domain.api.scoring.dto.ScoringModelResponse;
import com.portfolio.domain.scoring.entity.CriterionEntity;
import com.portfolio.domain.scoring.entity.ModelWeightEntity;
import com.portfolio.domain.scoring.entity.ProjectScoreEntity;
import com.portfolio.domain.scoring.entity.ScoringModelEntity;
import com.portfolio.domain.scoring.repository.CriterionRepository;
import com.portfolio.domain.scoring.repository.ModelWeightRepository;
import com.portfolio.domain.scoring.repository.ProjectScoreRepository;
import com.portfolio.domain.scoring.repository.ScoringModelRepository;
import com.portfolio.domain.scoring.service.ScoringQueryService;
import com.portfolio.domain.scoring.support.ScoreMappings;
import com.portfolio.domain.scoring.support.ScoringExceptions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ScoringQueryServiceImpl implements ScoringQueryService {

    private final CriterionRepository criteria;
    private final ScoringModelRepository models;
    private final ModelWeightRepository weights;
    private final ProjectScoreRepository scores;

    public List<CriterionResponse> listCriteria() {
        return criteria.findByActiveTrueOrderByCodeAsc().stream().map(this::toCriterion).toList();
    }

    public CriterionResponse getCriterion(UUID id) {
        CriterionEntity entity = criteria.findById(id)
                .orElseThrow(() -> ScoringExceptions.notFound("Criterion not found"));
        return toCriterion(entity);
    }

    public List<ScoringModelResponse> listModels() {
        return models.findAllByOrderByCodeAscVersionNoAsc().stream().map(this::toModel).toList();
    }

    public ScoringModelResponse getModel(UUID id) {
        ScoringModelEntity model = models.findById(id)
                .orElseThrow(() -> ScoringExceptions.notFound("Scoring model not found"));
        return toModel(model);
    }

    public List<ProjectScoreResponse> listScores(UUID projectId, UUID modelId, boolean currentOnly) {
        List<ProjectScoreEntity> rows;
        if (projectId != null && modelId != null) {
            rows = currentOnly
                    ? scores.findByProjectIdAndModelIdAndCurrentTrueOrderByTotalScoreDesc(projectId, modelId)
                    : scores.findByProjectIdAndModelIdOrderByCalculatedAtDesc(projectId, modelId);
        } else if (modelId != null) {
            rows = currentOnly
                    ? scores.findByModelIdAndCurrentTrueOrderByTotalScoreDesc(modelId)
                    : scores.findByModelIdOrderByCalculatedAtDesc(modelId);
        } else if (projectId != null) {
            rows = currentOnly
                    ? scores.findByProjectIdAndCurrentTrueOrderByTotalScoreDesc(projectId)
                    : scores.findByProjectIdOrderByCalculatedAtDesc(projectId);
        } else {
            rows = currentOnly
                    ? scores.findByCurrentTrueOrderByTotalScoreDesc()
                    : scores.findAllByOrderByCalculatedAtDesc();
        }
        return rows.stream().map(ScoreMappings::toResponse).toList();
    }

    private CriterionResponse toCriterion(CriterionEntity entity) {
        return new CriterionResponse(
                entity.getId(),
                entity.getCode(),
                entity.getName(),
                entity.getDescription(),
                entity.getValueType(),
                entity.getUnit(),
                entity.getDirection(),
                entity.getSource(),
                entity.getNormalizationMethod(),
                entity.isMandatory(),
                entity.getMinAllowed(),
                entity.getMaxAllowed(),
                entity.isActive());
    }

    private ScoringModelResponse toModel(ScoringModelEntity model) {
        List<ModelWeightEntity> weightRows = weights.findByIdModelIdOrderBySortOrderAsc(model.getId());
        Map<UUID, CriterionEntity> criterionById = criteria.findAllById(weightRows.stream()
                        .map(weight -> weight.getId().getCriterionId())
                        .toList())
                .stream()
                .collect(Collectors.toMap(CriterionEntity::getId, Function.identity()));
        List<ModelWeightResponse> mapped = new ArrayList<>();
        for (ModelWeightEntity weight : weightRows) {
            CriterionEntity criterion = criterionById.get(weight.getId().getCriterionId());
            mapped.add(new ModelWeightResponse(
                    weight.getId().getCriterionId(),
                    criterion == null ? null : criterion.getCode(),
                    criterion == null ? null : criterion.getName(),
                    criterion == null ? null : criterion.getDirection(),
                    criterion != null && criterion.isMandatory(),
                    weight.getWeight(),
                    weight.getSortOrder(),
                    weight.getFixedMin(),
                    weight.getFixedMax()));
        }
        return new ScoringModelResponse(
                model.getId(),
                model.getCode(),
                model.getName(),
                model.getDescription(),
                model.getVersionNo(),
                model.getStatus(),
                model.getMethod(),
                model.getMissingPolicy(),
                model.getCreatedBy(),
                model.getActivatedAt(),
                List.copyOf(mapped));
    }
}
