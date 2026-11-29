package com.portfolio.finance.snapshot;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CashFlowRepository extends JpaRepository<CashFlowEntity, UUID> {

    List<CashFlowEntity> findBySnapshotIdIn(Collection<UUID> snapshotIds);
}
