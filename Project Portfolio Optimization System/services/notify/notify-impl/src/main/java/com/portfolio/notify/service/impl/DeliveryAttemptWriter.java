package com.portfolio.notify.service.impl;

import com.portfolio.notify.entity.DeliveryAttemptEntity;
import com.portfolio.notify.repository.DeliveryAttemptRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DeliveryAttemptWriter {

    private final DeliveryAttemptRepository attempts;

    /** Runs after the notification transaction has committed, so it needs its own transaction. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void save(DeliveryAttemptEntity attempt) {
        attempts.save(attempt);
    }
}
