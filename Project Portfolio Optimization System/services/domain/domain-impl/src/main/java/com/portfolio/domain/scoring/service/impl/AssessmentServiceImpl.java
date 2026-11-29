package com.portfolio.domain.scoring.service.impl;

import com.portfolio.domain.api.scoring.dto.AssessmentResponse;
import com.portfolio.domain.api.scoring.dto.UpsertAssessmentRequest;
import com.portfolio.domain.project.repository.ProjectRepository;
import com.portfolio.domain.scoring.entity.AssessmentEntity;
import com.portfolio.domain.scoring.entity.CriterionEntity;
import com.portfolio.domain.scoring.entity.ModelWeightEntity;
import com.portfolio.domain.scoring.entity.ModelWeightId;
import com.portfolio.domain.scoring.entity.ScoringModelEntity;
import com.portfolio.domain.scoring.repository.AssessmentRepository;
import com.portfolio.domain.scoring.repository.CriterionRepository;
import com.portfolio.domain.scoring.repository.ModelWeightRepository;
import com.portfolio.domain.scoring.repository.ScoringModelRepository;
import com.portfolio.domain.scoring.service.AssessmentService;
import com.portfolio.domain.scoring.support.AssessmentStatuses;
import com.portfolio.domain.scoring.support.ScoringExceptions;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class AssessmentServiceImpl implements AssessmentService {

    private final AssessmentRepository assessments;
    private final ProjectRepository projects;
    private final ScoringModelRepository models;
    private final CriterionRepository criteria;
    private final ModelWeightRepository weights;

    @Transactional(readOnly = true)
    public List<AssessmentResponse> list(UUID projectId, UUID modelId) {
        if (projectId == null || modelId == null) {
            throw ScoringExceptions.badRequest(
                    "PROJECT_AND_MODEL_REQUIRED", "projectId and modelId are required");
        }
        return assessments.findByProjectIdAndModelIdOrderByCriterionIdAscUpdatedAtDesc(projectId, modelId).stream()
                .map(this::toResponse)
                .toList();
    }

    public AssessmentResponse upsert(UpsertAssessmentRequest request, UUID expertId) {
        if (request == null) {
            throw ScoringExceptions.badRequest("BAD_REQUEST", "Request is required");
        }
        if (expertId == null) {
            throw ScoringExceptions.badRequest("EXPERT_REQUIRED", "Expert is required");
        }
        if (request.projectId() == null) {
            throw ScoringExceptions.badRequest("PROJECT_REQUIRED", "Project is required");
        }
        if (!projects.existsById(request.projectId())) {
            throw ScoringExceptions.notFound("Project not found");
        }
        if (request.modelId() == null) {
            throw ScoringExceptions.badRequest("MODEL_REQUIRED", "Scoring model is required");
        }
        if (request.criterionId() == null) {
            throw ScoringExceptions.badRequest("CRITERION_REQUIRED", "Criterion is required");
        }
        ScoringModelEntity model = models.findById(request.modelId())
                .orElseThrow(() -> ScoringExceptions.notFound("Scoring model not found"));
        CriterionEntity criterion = criteria.findById(request.criterionId())
                .orElseThrow(() -> ScoringExceptions.notFound("Criterion not found"));
        if (!criterion.isActive()) {
            throw ScoringExceptions.badRequest("CRITERION_INACTIVE", "Criterion is not active");
        }
        ModelWeightEntity weight = weights.findById(new ModelWeightId(model.getId(), criterion.getId()))
                .orElseThrow(() -> ScoringExceptions.badRequest(
                        "CRITERION_NOT_IN_MODEL", "Criterion is not part of the scoring model"));
        if (request.rawValue() == null) {
            throw ScoringExceptions.badRequest("VALUE_REQUIRED", "Raw value is required");
        }
        if ("INTEGER".equals(criterion.getValueType()) && request.rawValue().stripTrailingZeros().scale() > 0) {
            throw ScoringExceptions.badRequest("VALUE_NOT_INTEGER", "Integer criterion requires a whole number");
        }
        assertInRange(request.rawValue(), criterion.getMinAllowed(), criterion.getMaxAllowed());
        assertInRange(request.rawValue(), weight.getFixedMin(), weight.getFixedMax());

        AssessmentEntity entity = assessments
                .findByProjectIdAndModelIdAndCriterionIdAndExpertId(
                        request.projectId(), model.getId(), criterion.getId(), expertId)
                .orElseGet(AssessmentEntity::new);
        if (entity.getId() != null
                && !AssessmentStatuses.DRAFT.equals(entity.getStatus())
                && !AssessmentStatuses.REJECTED.equals(entity.getStatus())) {
            throw ScoringExceptions.conflict(
                    "ASSESSMENT_LOCKED", "Submitted assessment cannot be changed");
        }
        if (entity.getId() == null) {
            entity.setProjectId(request.projectId());
            entity.setModelId(model.getId());
            entity.setCriterionId(criterion.getId());
            entity.setExpertId(expertId);
            entity.setStatus(AssessmentStatuses.DRAFT);
        }
        entity.setRawValue(request.rawValue());
        entity.setComment(request.comment());
        entity.setStatus(AssessmentStatuses.DRAFT);
        entity.setSubmittedAt(null);
        return toResponse(assessments.save(entity));
    }

    public AssessmentResponse submit(UUID id) {
        AssessmentEntity entity = assessments.findById(id)
                .orElseThrow(() -> ScoringExceptions.notFound("Assessment not found"));
        if (!AssessmentStatuses.DRAFT.equals(entity.getStatus())) {
            throw ScoringExceptions.badRequest(
                    "ILLEGAL_ASSESSMENT_STATUS", "Only a draft assessment can be submitted");
        }
        entity.setStatus(AssessmentStatuses.SUBMITTED);
        entity.setSubmittedAt(Instant.now());
        return toResponse(assessments.save(entity));
    }

    private static void assertInRange(BigDecimal value, BigDecimal min, BigDecimal max) {
        if (min != null && value.compareTo(min) < 0) {
            throw ScoringExceptions.badRequest("VALUE_OUT_OF_RANGE", "Raw value is below the allowed minimum");
        }
        if (max != null && value.compareTo(max) > 0) {
            throw ScoringExceptions.badRequest("VALUE_OUT_OF_RANGE", "Raw value is above the allowed maximum");
        }
    }

    private AssessmentResponse toResponse(AssessmentEntity entity) {
        return new AssessmentResponse(
                entity.getId(),
                entity.getProjectId(),
                entity.getModelId(),
                entity.getCriterionId(),
                entity.getExpertId(),
                entity.getRawValue(),
                entity.getComment(),
                entity.getStatus(),
                entity.getSubmittedAt());
    }
}
