package com.portfolio.notify.repository;

import com.portfolio.notify.entity.DeliveryAttemptEntity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeliveryAttemptRepository extends JpaRepository<DeliveryAttemptEntity, UUID> {}
