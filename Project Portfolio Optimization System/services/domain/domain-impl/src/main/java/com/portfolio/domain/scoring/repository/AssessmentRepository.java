package com.portfolio.domain.scoring.repository;

import com.portfolio.domain.scoring.entity.AssessmentEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssessmentRepository extends JpaRepository<AssessmentEntity, UUID> {

    List<AssessmentEntity> findByProjectIdAndModelIdOrderByCriterionIdAscUpdatedAtDesc(UUID projectId, UUID modelId);

    Optional<AssessmentEntity> findByProjectIdAndModelIdAndCriterionIdAndExpertId(
            UUID projectId, UUID modelId, UUID criterionId, UUID expertId);

    List<AssessmentEntity> findByModelIdAndProjectIdInAndStatusIn(
            UUID modelId, Collection<UUID> projectIds, Collection<String> statuses);

    @Query("""
            select distinct a.projectId from AssessmentEntity a
            where a.modelId = :modelId and a.status in ('SUBMITTED', 'ACCEPTED')
            """)
    List<UUID> findDistinctProjectIdsByModelId(@Param("modelId") UUID modelId);
}
