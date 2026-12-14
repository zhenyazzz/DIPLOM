package com.portfolio.domain.portfolio.repository;

import com.portfolio.domain.portfolio.entity.ApprovalEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApprovalRepository extends JpaRepository<ApprovalEntity, UUID> {

    Optional<ApprovalEntity> findByScenarioIdAndRunId(UUID scenarioId, UUID runId);

    boolean existsByScenarioIdAndDecision(UUID scenarioId, String decision);

    List<ApprovalEntity> findAllByOrderByAssignedAtDesc();

    List<ApprovalEntity> findByDecisionOrderByAssignedAtDesc(String decision);

    List<ApprovalEntity> findByScenarioIdOrderByAssignedAtDesc(UUID scenarioId);

    List<ApprovalEntity> findByScenarioIdAndDecisionOrderByAssignedAtDesc(UUID scenarioId, String decision);
}
