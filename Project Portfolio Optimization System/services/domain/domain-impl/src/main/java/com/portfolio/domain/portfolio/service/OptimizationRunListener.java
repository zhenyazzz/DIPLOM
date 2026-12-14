package com.portfolio.domain.portfolio.service;

import java.util.concurrent.Executor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
public class OptimizationRunListener {

    private final OptimizationService jobs;
    private final Executor portfolioRunExecutor;

    public OptimizationRunListener(
            OptimizationService jobs, @Qualifier("portfolioRunExecutor") Executor portfolioRunExecutor) {
        this.jobs = jobs;
        this.portfolioRunExecutor = portfolioRunExecutor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onQueued(RunQueuedEvent event) {
        portfolioRunExecutor.execute(() -> {
            try {
                jobs.execute(event.runId());
            } catch (RuntimeException ex) {
                log.warn("Optimization run {} failed: {}", event.runId(), ex.getMessage());
            }
        });
    }
}
