package com.portfolio.domain.portfolio.entity;

import tools.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "optimization_runs", schema = "domain")
@Getter
@Setter
@NoArgsConstructor
public class OptimizationRunEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "scenario_id", nullable = false)
    private UUID scenarioId;

    @Column(name = "scenario_version", nullable = false)
    private long scenarioVersion;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "algorithm_code", nullable = false, length = 60)
    private String algorithmCode;

    @Column(name = "algorithm_version", nullable = false, length = 40)
    private String algorithmVersion;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private JsonNode parameters;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "input_snapshot", nullable = false)
    private JsonNode inputSnapshot;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "input_sha256", nullable = false, length = 64)
    private String inputSha256;

    @Column(name = "objective_value", precision = 19, scale = 8)
    private BigDecimal objectiveValue;

    @Column(name = "budget_used", precision = 19, scale = 4)
    private BigDecimal budgetUsed;

    @Column(name = "requested_by", nullable = false)
    private UUID requestedBy;

    @Column(name = "queued_at", nullable = false)
    private Instant queuedAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "execution_seconds", precision = 12, scale = 4)
    private BigDecimal executionSeconds;

    @Column(name = "error_code", length = 80)
    private String errorCode;

    @Column(name = "error_message")
    private String errorMessage;

    @PrePersist
    void onCreate() {
        if (queuedAt == null) {
            queuedAt = Instant.now();
        }
        if (status == null) {
            status = "QUEUED";
        }
    }
}
