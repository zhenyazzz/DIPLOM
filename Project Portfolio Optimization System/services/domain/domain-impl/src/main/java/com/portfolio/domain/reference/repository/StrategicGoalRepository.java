package com.portfolio.domain.reference.repository;

import com.portfolio.domain.reference.entity.StrategicGoalEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StrategicGoalRepository extends JpaRepository<StrategicGoalEntity, UUID> {

    @Cacheable(cacheNames = "strategic-goals", key = "'id:' + #id")
    @Override
    Optional<StrategicGoalEntity> findById(UUID id);

    @Cacheable(cacheNames = "strategic-goals", key = "'code:' + #code.toLowerCase()")
    Optional<StrategicGoalEntity> findByCodeIgnoreCase(String code);
}
