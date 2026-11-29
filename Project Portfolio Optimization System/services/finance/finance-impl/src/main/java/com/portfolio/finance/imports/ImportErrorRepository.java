package com.portfolio.finance.imports;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportErrorRepository extends JpaRepository<ImportErrorEntity, UUID> {

    List<ImportErrorEntity> findBySessionIdInOrderByRowNoAsc(Collection<UUID> sessionIds);
}
