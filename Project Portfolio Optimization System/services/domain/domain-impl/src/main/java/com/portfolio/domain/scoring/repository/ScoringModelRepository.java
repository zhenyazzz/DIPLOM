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


    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from ScoringModelEntity m where m.id = :id")
    Optional<ScoringModelEntity> findLockedById(@Param("id") UUID id);

    @Query("select coalesce(max(m.versionNo), 0) from ScoringModelEntity m where m.code = :code")
    int maxVersionNoByCode(@Param("code") String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select m from ScoringModelEntity m
            where m.code = :code and m.status = 'ACTIVE' and m.id <> :id
            """)
    List<ScoringModelEntity> lockOtherActiveByCode(@Param("code") String code, @Param("id") UUID id);
}
