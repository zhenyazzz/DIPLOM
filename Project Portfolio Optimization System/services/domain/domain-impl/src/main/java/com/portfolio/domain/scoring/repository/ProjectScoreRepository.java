package com.portfolio.domain.scoring.repository;

import com.portfolio.domain.scoring.entity.ProjectScoreEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProjectScoreRepository extends JpaRepository<ProjectScoreEntity, UUID> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update ProjectScoreEntity s
            set s.current = false
            where s.projectId = :projectId and s.modelId = :modelId and s.current = true
            """)
    int clearCurrent(@Param("projectId") UUID projectId, @Param("modelId") UUID modelId);

    Optional<ProjectScoreEntity> findByProjectIdAndModelIdAndInputFingerprint(
            UUID projectId, UUID modelId, String inputFingerprint);

    List<ProjectScoreEntity> findByProjectIdAndModelIdAndCurrentTrueOrderByTotalScoreDesc(
            UUID projectId, UUID modelId);

    List<ProjectScoreEntity> findByProjectIdAndModelIdOrderByCalculatedAtDesc(UUID projectId, UUID modelId);

    List<ProjectScoreEntity> findByModelIdAndCurrentTrueOrderByTotalScoreDesc(UUID modelId);

    List<ProjectScoreEntity> findByModelIdOrderByCalculatedAtDesc(UUID modelId);

    List<ProjectScoreEntity> findByProjectIdAndCurrentTrueOrderByTotalScoreDesc(UUID projectId);

    List<ProjectScoreEntity> findByProjectIdOrderByCalculatedAtDesc(UUID projectId);

    List<ProjectScoreEntity> findByCurrentTrueOrderByTotalScoreDesc();

    List<ProjectScoreEntity> findAllByOrderByCalculatedAtDesc();
}
