package com.portfolio.domain.scoring.repository;

import com.portfolio.domain.scoring.entity.ScoringModelEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ScoringModelRepository extends JpaRepository<ScoringModelEntity, UUID> {

    List<ScoringModelEntity> findAllByOrderByCodeAscVersionNoAsc();

    /**
     * Serializes score calculation for one model so the clear-then-save {@code is_current} flip
     * commits as a single current row.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from ScoringModelEntity m where m.id = :id")
    Optional<ScoringModelEntity> findLockedById(@Param("id") UUID id);
}
