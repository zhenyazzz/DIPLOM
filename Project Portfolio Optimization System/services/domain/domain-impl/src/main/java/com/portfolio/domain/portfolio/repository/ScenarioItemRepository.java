package com.portfolio.domain.portfolio.repository;

import com.portfolio.domain.portfolio.entity.ScenarioItemEntity;
import com.portfolio.domain.portfolio.entity.ScenarioItemId;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScenarioItemRepository extends JpaRepository<ScenarioItemEntity, ScenarioItemId> {

    List<ScenarioItemEntity> findByIdScenarioIdOrderByIdProjectIdAsc(UUID scenarioId);
}
