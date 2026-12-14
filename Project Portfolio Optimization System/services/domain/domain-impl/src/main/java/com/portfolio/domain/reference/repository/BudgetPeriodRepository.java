package com.portfolio.domain.reference.repository;

import com.portfolio.domain.reference.entity.BudgetPeriodEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BudgetPeriodRepository extends JpaRepository<BudgetPeriodEntity, UUID> {

    boolean existsByCode(String code);

    boolean existsByCodeAndIdNot(String code, UUID id);

    List<BudgetPeriodEntity> findAllByOrderByStartsOnAscCodeAsc();

    List<BudgetPeriodEntity> findByStatusOrderByStartsOnAscCodeAsc(String status);

    @Query(value = "select count(*) from domain.scenarios where budget_period_id = :id", nativeQuery = true)
    long countScenarioReferences(@Param("id") UUID id);
}
