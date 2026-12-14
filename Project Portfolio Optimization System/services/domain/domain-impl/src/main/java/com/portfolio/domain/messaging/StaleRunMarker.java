package com.portfolio.domain.messaging;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class StaleRunMarker {

    private final JdbcTemplate jdbc;

    @Transactional
    public int markStale() {
        return markWhere("status IN ('QUEUED', 'RUNNING', 'OPTIMAL', 'FEASIBLE')");
    }

    @Transactional
    public int markStaleForScenario(UUID scenarioId) {
        return jdbc.update(
                """
                UPDATE domain.optimization_runs
                SET status = 'STALE'
                WHERE scenario_id = ?
                  AND status IN ('QUEUED', 'RUNNING', 'OPTIMAL', 'FEASIBLE')
                """,
                scenarioId);
    }

    @Transactional
    public int failInterrupted() {
        return jdbc.update(
                """
                UPDATE domain.optimization_runs
                SET status = 'FAILED',
                    error_code = 'INTERRUPTED',
                    error_message = 'Run was interrupted before completion',
                    finished_at = COALESCE(finished_at, now())
                WHERE status IN ('QUEUED', 'RUNNING')
                """);
    }

    private int markWhere(String predicate) {
        return jdbc.update(
                """
                UPDATE domain.optimization_runs
                SET status = 'STALE'
                WHERE %s
                """.formatted(predicate));
    }
}
