package com.portfolio.domain.portfolio.repository;

import com.portfolio.domain.portfolio.entity.RunItemEntity;
import com.portfolio.domain.portfolio.entity.RunItemId;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RunItemRepository extends JpaRepository<RunItemEntity, RunItemId> {

    List<RunItemEntity> findByIdRunIdOrderByIdProjectIdAsc(UUID runId);

    @Modifying(flushAutomatically = true)
    @Query("delete from RunItemEntity item where item.id.runId = :runId")
    int deleteByRunId(@Param("runId") UUID runId);
}
