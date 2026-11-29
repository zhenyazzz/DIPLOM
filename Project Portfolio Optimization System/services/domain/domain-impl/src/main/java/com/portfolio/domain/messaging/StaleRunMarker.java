package com.portfolio.domain.messaging;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StaleRunMarker {

    private final JdbcTemplate jdbc;

    public StaleRunMarker(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public int markStale() {
        return jdbc.update(
                """
                UPDATE domain.optimization_runs
                SET status = 'STALE'
                WHERE status IN ('QUEUED', 'RUNNING', 'OPTIMAL', 'FEASIBLE')
                """);
    }
}
