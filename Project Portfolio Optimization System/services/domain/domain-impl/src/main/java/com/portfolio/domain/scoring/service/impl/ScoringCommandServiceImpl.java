package com.portfolio.domain.scoring.service.impl;

import com.portfolio.domain.api.scoring.dto.CreateScoringModelRequest;
import com.portfolio.domain.api.scoring.dto.CriterionResponse;
import com.portfolio.domain.api.scoring.dto.CriterionWriteRequest;
import com.portfolio.domain.api.scoring.dto.ModelWeightInput;
import com.portfolio.domain.api.scoring.dto.ScoringModelResponse;
import com.portfolio.domain.audit.service.AuditService;
import com.portfolio.domain.audit.support.AuditActions;
import com.portfolio.domain.audit.support.AuditEntities;
import com.portfolio.domain.audit.support.AuditOutcomes;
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
import com.portfolio.domain.scoring.support.ScoringExceptions;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class ScoringCommandServiceImpl implements ScoringCommandService {

    private static final String STATUS_DRAFT = "DRAFT";
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_RETIRED = "RETIRED";
    private static final String METHOD_SAW = "SAW";
    private static final String POLICY_REJECT = "REJECT_PROJECT";
    private static final BigDecimal WEIGHT_TOLERANCE = new BigDecimal("0.000001");
    private static final Set<String> VALUE_TYPES =
            Set.of("NUMBER", "PERCENT", "CURRENCY", "INTEGER", "RATING");
    private static final Set<String> DIRECTIONS = Set.of("MAX", "MIN");
    private static final Set<String> SOURCES = Set.of("MANUAL", "COMPUTED");
    private static final Set<String> NORMALIZATIONS = Set.of("MIN_MAX", "RATIO", "MANUAL_SCALE");
    private static final Set<String> POLICIES = Set.of("REJECT_PROJECT", "NEUTRAL_VALUE");

    private final CriterionRepository criteria;
    private final ScoringModelRepository models;
    private final ModelWeightRepository weights;
    private final ScoringQueryService queries;
    private final StaleRunMarker runs;
    private final PortfolioNotifier notifier;
    private final AuditService audit;

    public CriterionResponse createCriterion(CriterionWriteRequest request) {
        if (request == null) {
            throw ScoringExceptions.badRequest("BAD_REQUEST", "Request is required");
        }
        String code = requireCode(request.code(), 60);
        if (criteria.findByCode(code).isPresent()) {
            throw ScoringExceptions.conflict("DUPLICATE_CODE", "Criterion code already exists");
        }
        CriterionEntity entity = new CriterionEntity();
        applyCriterion(entity, request, code, true);
        try {
            criteria.saveAndFlush(entity);
        } catch (DataIntegrityViolationException ex) {
            if (constraint(ex, "uk_criteria_code")) {
                throw ScoringExceptions.conflict("DUPLICATE_CODE", "Criterion code already exists");
            }
            throw ex;
        }
        return queries.getCriterion(entity.getId());
    }

    public CriterionResponse updateCriterion(UUID id, CriterionWriteRequest request) {
        if (id == null) {
            throw ScoringExceptions.badRequest("CRITERION_REQUIRED", "Criterion is required");
        }
        if (request == null) {
            throw ScoringExceptions.badRequest("BAD_REQUEST", "Request is required");
        }
        CriterionEntity entity = criteria.findById(id)
                .orElseThrow(() -> ScoringExceptions.notFound("Criterion not found"));
        String code = requireCode(request.code(), 60);
        criteria.findByCode(code).ifPresent(other -> {
            if (!other.getId().equals(entity.getId())) {
                throw ScoringExceptions.conflict("DUPLICATE_CODE", "Criterion code already exists");
            }
        });
        applyCriterion(entity, request, code, false);
        try {
            criteria.saveAndFlush(entity);
        } catch (DataIntegrityViolationException ex) {
            if (constraint(ex, "uk_criteria_code")) {
                throw ScoringExceptions.conflict("DUPLICATE_CODE", "Criterion code already exists");
            }
            throw ex;
        }
        return queries.getCriterion(entity.getId());
    }

    public CriterionResponse deactivateCriterion(UUID id) {
        if (id == null) {
            throw ScoringExceptions.badRequest("CRITERION_REQUIRED", "Criterion is required");
        }
        CriterionEntity entity = criteria.findById(id)
                .orElseThrow(() -> ScoringExceptions.notFound("Criterion not found"));
        entity.setActive(false);
        criteria.saveAndFlush(entity);
        return queries.getCriterion(entity.getId());
    }

    public ScoringModelResponse createModel(CreateScoringModelRequest request, UUID actorId) {
        if (request == null) {
            throw ScoringExceptions.badRequest("BAD_REQUEST", "Request is required");
        }
        if (actorId == null) {
            throw ScoringExceptions.badRequest("ACTOR_REQUIRED", "Actor is required");
        }
        String code = requireCode(request.code(), 60);
        String name = requireName(request.name(), 180);
        List<ModelWeightInput> inputs = request.weights();
        if (inputs == null || inputs.isEmpty()) {
            throw ScoringExceptions.badRequest("MODEL_HAS_NO_WEIGHTS", "Scoring model has no weights");
        }
        String method = enumOrDefault(request.method(), Set.of(METHOD_SAW), "INVALID_METHOD", "Only SAW is supported", METHOD_SAW);
        String policy = enumOrDefault(
                request.missingPolicy(), POLICIES, "INVALID_MISSING_POLICY", "Missing policy is not supported", POLICY_REJECT);

        Set<UUID> seen = new HashSet<>();
        List<PreparedWeight> prepared = new ArrayList<>();
        for (int index = 0; index < inputs.size(); index++) {
            prepared.add(prepareWeight(inputs.get(index), index, seen));
        }

        ScoringModelEntity model = new ScoringModelEntity();
        model.setCode(code);
        model.setName(name);
        model.setDescription(blankToNull(request.description()));
        model.setVersionNo(models.maxVersionNoByCode(code) + 1);
        model.setStatus(STATUS_DRAFT);
        model.setMethod(method);
        model.setMissingPolicy(policy);
        model.setCreatedBy(actorId);
        try {
            models.saveAndFlush(model);
        } catch (DataIntegrityViolationException ex) {
            if (constraint(ex, "uk_scoring_models_code_version")) {
                throw ScoringExceptions.conflict("DUPLICATE_VERSION", "Scoring model version already exists");
            }
            throw ex;
        }

        List<ModelWeightEntity> rows = new ArrayList<>();
        for (PreparedWeight item : prepared) {
            ModelWeightEntity row = new ModelWeightEntity();
            row.setId(new ModelWeightId(model.getId(), item.criterionId()));
            row.setWeight(item.weight());
            row.setSortOrder(item.sortOrder());
            row.setFixedMin(item.fixedMin());
            row.setFixedMax(item.fixedMax());
            rows.add(row);
        }
        weights.saveAll(rows);
        models.flush();
        return queries.getModel(model.getId());
    }

    public ScoringModelResponse activateModel(UUID id, UUID actorId) {
        if (id == null) {
            throw ScoringExceptions.badRequest("MODEL_REQUIRED", "Scoring model is required");
        }
        ScoringModelEntity model = models.findLockedById(id)
                .orElseThrow(() -> ScoringExceptions.notFound("Scoring model not found"));
        if (STATUS_ACTIVE.equals(model.getStatus())) {
            return queries.getModel(model.getId());
        }
        if (!STATUS_DRAFT.equals(model.getStatus())) {
            throw ScoringExceptions.badRequest("ILLEGAL_MODEL_STATUS", "Only a draft model can be activated");
        }
        List<ModelWeightEntity> weightRows = weights.findByIdModelIdOrderBySortOrderAsc(model.getId());
        if (weightRows.isEmpty()) {
            throw ScoringExceptions.badRequest("MODEL_HAS_NO_WEIGHTS", "Scoring model has no weights");
        }
        if (!weightsSumToOne(weightRows)) {
            throw ScoringExceptions.badRequest("WEIGHTS_NOT_NORMALIZED", "Criterion weights must sum to 1");
        }
        List<ScoringModelEntity> others = models.lockOtherActiveByCode(model.getCode(), model.getId());
        for (ScoringModelEntity other : others) {
            other.setStatus(STATUS_RETIRED);
        }
        model.setStatus(STATUS_ACTIVE);
        model.setActivatedAt(Instant.now());
        models.saveAndFlush(model);
        int stale = runs.markStale();
        UUID notifyActor = actorId != null ? actorId : model.getCreatedBy();
        audit.record(
                notifyActor,
                AuditActions.MODEL_ACTIVATED,
                AuditEntities.SCORING_MODEL,
                model.getId(),
                AuditOutcomes.SUCCESS,
                "{\"code\":\"" + model.getCode() + "\",\"staleRuns\":" + stale + "}");
        if (stale > 0) {
            audit.record(
                    notifyActor,
                    AuditActions.RUN_STALE,
                    AuditEntities.SCORING_MODEL,
                    model.getId(),
                    AuditOutcomes.SUCCESS,
                    "{\"staleRuns\":" + stale + "}");
        }
        notifier.modelActivated(notifyActor, model.getId(), model.getCode(), stale);
        return queries.getModel(model.getId());
    }

    private PreparedWeight prepareWeight(ModelWeightInput input, int index, Set<UUID> seen) {
        if (input == null || input.criterionId() == null) {
            throw ScoringExceptions.badRequest("CRITERION_REQUIRED", "Criterion is required");
        }
        if (!seen.add(input.criterionId())) {
            throw ScoringExceptions.badRequest("DUPLICATE_CRITERION", "Criterion is listed more than once");
        }
        CriterionEntity criterion = criteria.findById(input.criterionId())
                .orElseThrow(() -> ScoringExceptions.notFound("Criterion not found"));
        if (!criterion.isActive()) {
            throw ScoringExceptions.badRequest("CRITERION_INACTIVE", "Criterion is not active");
        }
        applyWeightFlags(criterion, input);
        BigDecimal weight = requireWeight(input.weight());
        int sortOrder = input.sortOrder() == null ? index + 1 : input.sortOrder();
        if (sortOrder < 0) {
            throw ScoringExceptions.badRequest("INVALID_SORT_ORDER", "Sort order must be greater than or equal to 0");
        }
        assertBounds(input.fixedMin(), input.fixedMax(), true);
        return new PreparedWeight(criterion.getId(), weight, sortOrder, input.fixedMin(), input.fixedMax());
    }

    private void applyWeightFlags(CriterionEntity criterion, ModelWeightInput input) {
        boolean changed = false;
        if (input.direction() != null && !input.direction().isBlank()) {
            String direction = requireEnum(input.direction(), DIRECTIONS, "INVALID_DIRECTION", "Direction must be MAX or MIN");
            if (!direction.equals(criterion.getDirection())) {
                criterion.setDirection(direction);
                changed = true;
            }
        }
        if (input.mandatory() != null && input.mandatory().booleanValue() != criterion.isMandatory()) {
            criterion.setMandatory(input.mandatory());
            changed = true;
        }
        if (changed) {
            criteria.save(criterion);
        }
    }

    private void applyCriterion(CriterionEntity entity, CriterionWriteRequest request, String code, boolean creating) {
        entity.setCode(code);
        entity.setName(requireName(request.name(), 160));
        entity.setDescription(blankToNull(request.description()));
        entity.setValueType(requireEnum(
                request.valueType(), VALUE_TYPES, "INVALID_VALUE_TYPE", "Value type is not supported"));
        entity.setUnit(optionalText(request.unit(), 40, "UNIT_TOO_LONG", "Unit is too long"));
        entity.setDirection(requireEnum(request.direction(), DIRECTIONS, "INVALID_DIRECTION", "Direction must be MAX or MIN"));
        String sourceFallback = creating ? "MANUAL" : entity.getSource();
        String normalizationFallback = creating ? "MIN_MAX" : entity.getNormalizationMethod();
        entity.setSource(enumOrDefault(
                request.source(), SOURCES, "INVALID_SOURCE", "Source must be MANUAL or COMPUTED", sourceFallback));
        entity.setNormalizationMethod(enumOrDefault(
                request.normalizationMethod(),
                NORMALIZATIONS,
                "INVALID_NORMALIZATION",
                "Normalization method is not supported",
                normalizationFallback));
        if (request.mandatory() != null) {
            entity.setMandatory(request.mandatory());
        } else if (creating) {
            entity.setMandatory(true);
        }
        assertBounds(request.minAllowed(), request.maxAllowed(), false);
        entity.setMinAllowed(request.minAllowed());
        entity.setMaxAllowed(request.maxAllowed());
        if (creating) {
            entity.setActive(true);
        }
    }

    private static boolean weightsSumToOne(List<ModelWeightEntity> rows) {
        BigDecimal sum = BigDecimal.ZERO;
        for (ModelWeightEntity row : rows) {
            if (row.getWeight() == null || row.getWeight().signum() < 0) {
                return false;
            }
            sum = sum.add(row.getWeight());
        }
        return sum.subtract(BigDecimal.ONE).abs().compareTo(WEIGHT_TOLERANCE) <= 0;
    }

    private static BigDecimal requireWeight(BigDecimal weight) {
        if (weight == null) {
            throw ScoringExceptions.badRequest("INVALID_WEIGHT", "Weight is required");
        }
        if (weight.signum() < 0) {
            throw ScoringExceptions.badRequest("INVALID_WEIGHT", "Weight must be greater than or equal to 0");
        }
        BigDecimal stored = weight.stripTrailingZeros();
        if (stored.scale() < 0) {
            stored = stored.setScale(0);
        }
        if (stored.scale() > 8 || stored.precision() > 12) {
            throw ScoringExceptions.badRequest("INVALID_WEIGHT", "Weight must fit NUMERIC(12,8)");
        }
        return stored;
    }

    private static void assertBounds(BigDecimal min, BigDecimal max, boolean strict) {
        if (min == null || max == null) {
            return;
        }
        int compared = max.compareTo(min);
        if (strict ? compared <= 0 : compared < 0) {
            throw ScoringExceptions.badRequest("INVALID_BOUNDS", "Upper bound must not be below the lower bound");
        }
    }

    private static String requireCode(String raw, int max) {
        if (raw == null || raw.isBlank()) {
            throw ScoringExceptions.badRequest("CODE_REQUIRED", "Code is required");
        }
        String code = raw.trim();
        if (code.length() > max) {
            throw ScoringExceptions.badRequest("CODE_TOO_LONG", "Code is too long");
        }
        return code;
    }

    private static String requireName(String raw, int max) {
        if (raw == null || raw.isBlank()) {
            throw ScoringExceptions.badRequest("NAME_REQUIRED", "Name is required");
        }
        String name = raw.trim();
        if (name.length() > max) {
            throw ScoringExceptions.badRequest("NAME_TOO_LONG", "Name is too long");
        }
        return name;
    }

    private static String optionalText(String raw, int max, String code, String message) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        if (value.length() > max) {
            throw ScoringExceptions.badRequest(code, message);
        }
        return value;
    }

    private static String blankToNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.trim();
    }

    private static String enumOrDefault(
            String value, Set<String> allowed, String code, String message, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return requireEnum(value, allowed, code, message);
    }

    private static String requireEnum(String value, Set<String> allowed, String code, String message) {
        if (value == null || value.isBlank()) {
            throw ScoringExceptions.badRequest(code, message);
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw ScoringExceptions.badRequest(code, message);
        }
        return normalized;
    }

    private static boolean constraint(DataIntegrityViolationException ex, String name) {
        Throwable current = ex;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && message.contains(name)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private record PreparedWeight(
            UUID criterionId, BigDecimal weight, int sortOrder, BigDecimal fixedMin, BigDecimal fixedMax) {}
}
