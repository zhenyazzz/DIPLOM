package com.portfolio.domain.scoring.support;

import com.portfolio.domain.api.scoring.dto.CriterionContributionResponse;
import com.portfolio.domain.api.scoring.dto.ProjectScoreResponse;
import com.portfolio.domain.scoring.entity.CriterionContributionDocument;
import com.portfolio.domain.scoring.entity.ProjectScoreEntity;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ScoreMappings {

    private ScoreMappings() {}

    public static ProjectScoreResponse toResponse(ProjectScoreEntity entity) {
        return new ProjectScoreResponse(
                entity.getId(),
                entity.getProjectId(),
                entity.getModelId(),
                entity.getTotalScore(),
                contributions(entity.getCriterionContributions()),
                entity.getInputFingerprint(),
                entity.getCalculatedAt(),
                entity.isCurrent());
    }

    private static Map<String, CriterionContributionResponse> contributions(
            Map<String, CriterionContributionDocument> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        Map<String, CriterionContributionResponse> mapped = new LinkedHashMap<>();
        source.forEach((code, item) -> {
            if (item == null) {
                return;
            }
            mapped.put(
                    code,
                    new CriterionContributionResponse(
                            item.getRaw(), item.getNormalized(), item.getWeight(), item.getContribution()));
        });
        return mapped;
    }
}
