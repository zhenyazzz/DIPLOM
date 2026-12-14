package com.portfolio.domain.scoring.repository;

import com.portfolio.domain.scoring.entity.CriterionEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CriterionRepository extends JpaRepository<CriterionEntity, UUID> {

    List<CriterionEntity> findByActiveTrueOrderByCodeAsc();

    Optional<CriterionEntity> findByCode(String code);
}
