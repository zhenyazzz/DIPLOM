package com.portfolio.domain.scoring.repository;

import com.portfolio.domain.scoring.entity.ModelWeightEntity;
import com.portfolio.domain.scoring.entity.ModelWeightId;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ModelWeightRepository extends JpaRepository<ModelWeightEntity, ModelWeightId> {

    @Query("""
            select w from ModelWeightEntity w
            where w.id.modelId = :modelId
            order by w.sortOrder asc, w.id.criterionId asc
            """)
    List<ModelWeightEntity> findByIdModelIdOrderBySortOrderAsc(@Param("modelId") UUID modelId);
}
