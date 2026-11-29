package com.portfolio.finance.imports;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ImportSessionRepository extends JpaRepository<ImportSessionEntity, UUID> {

    List<ImportSessionEntity> findAllByOrderByCreatedAtDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ImportSessionEntity s where s.id = :id")
    Optional<ImportSessionEntity> findForUpdate(@Param("id") UUID id);
}
