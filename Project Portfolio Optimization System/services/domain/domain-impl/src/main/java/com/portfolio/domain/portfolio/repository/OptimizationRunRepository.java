package com.portfolio.domain.portfolio.repository;

import com.portfolio.domain.portfolio.entity.OptimizationRunEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OptimizationRunRepository extends JpaRepository<OptimizationRunEntity, UUID> {

    List<OptimizationRunEntity> findByScenarioIdOrderByQueuedAtDesc(UUID scenarioId);
}
