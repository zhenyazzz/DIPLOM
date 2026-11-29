package com.portfolio.domain.reference.repository;

import com.portfolio.domain.reference.entity.StrategicGoalEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StrategicGoalRepository extends JpaRepository<StrategicGoalEntity, UUID> {

    Optional<StrategicGoalEntity> findByCodeIgnoreCase(String code);
}
