package com.portfolio.domain.reference.repository;

import com.portfolio.domain.reference.entity.StrategicGoalEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StrategicGoalRepository extends JpaRepository<StrategicGoalEntity, UUID> {

    @Cacheable(cacheNames = "strategic-goals", key = "'id:' + #id")
    @Override
    Optional<StrategicGoalEntity> findById(UUID id);

    @Cacheable(cacheNames = "strategic-goals", key = "'code:' + #code.toLowerCase()")
    Optional<StrategicGoalEntity> findByCodeIgnoreCase(String code);

    boolean existsByCode(String code);

    boolean existsByCodeAndIdNot(String code, UUID id);

    List<StrategicGoalEntity> findAllByOrderByCodeAsc();

    List<StrategicGoalEntity> findByActiveOrderByCodeAsc(boolean active);

    @Query(value = "select count(*) from domain.project_goals where strategic_goal_id = :id", nativeQuery = true)
    long countProjectReferences(@Param("id") UUID id);
}
