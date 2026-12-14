package com.portfolio.domain.portfolio.repository;

import com.portfolio.domain.portfolio.entity.ReportEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportRepository extends JpaRepository<ReportEntity, UUID> {

    List<ReportEntity> findAllByOrderByGeneratedAtDesc();

    List<ReportEntity> findByScenarioIdOrderByGeneratedAtDesc(UUID scenarioId);

    List<ReportEntity> findByRunIdOrderByGeneratedAtDesc(UUID runId);
}
