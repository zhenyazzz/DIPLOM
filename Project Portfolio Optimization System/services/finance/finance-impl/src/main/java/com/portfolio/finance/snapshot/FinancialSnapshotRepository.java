package com.portfolio.finance.snapshot;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FinancialSnapshotRepository extends JpaRepository<FinancialSnapshotEntity, UUID> {

    Optional<FinancialSnapshotEntity> findFirstByOrderByPublishedAtDesc();
}
