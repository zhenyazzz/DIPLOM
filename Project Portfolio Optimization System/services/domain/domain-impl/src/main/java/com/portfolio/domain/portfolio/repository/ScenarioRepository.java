package com.portfolio.domain.portfolio.repository;

import com.portfolio.domain.portfolio.entity.ScenarioEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ScenarioRepository extends JpaRepository<ScenarioEntity, UUID> {

    boolean existsByCode(String code);

    List<ScenarioEntity> findAllByOrderByCreatedAtDesc();

    List<ScenarioEntity> findByStatusOrderByCreatedAtDesc(String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ScenarioEntity s where s.id = :id")
    Optional<ScenarioEntity> findLockedById(@Param("id") UUID id);
}
