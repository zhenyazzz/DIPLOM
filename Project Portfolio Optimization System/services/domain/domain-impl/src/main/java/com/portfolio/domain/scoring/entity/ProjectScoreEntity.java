package com.portfolio.domain.scoring.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "project_scores", schema = "domain")
@Getter
@Setter
@NoArgsConstructor
public class ProjectScoreEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "model_id", nullable = false)
    private UUID modelId;

    @Column(name = "total_score", nullable = false, precision = 14, scale = 10)
    private BigDecimal totalScore;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "criterion_contributions", nullable = false)
    private Map<String, CriterionContributionDocument> criterionContributions = new LinkedHashMap<>();

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "input_fingerprint", nullable = false, length = 64)
    private String inputFingerprint;

    @Column(name = "calculated_at", nullable = false)
    private Instant calculatedAt;

    @Column(name = "is_current", nullable = false)
    private boolean current = true;

    @PrePersist
    void onCreate() {
        if (calculatedAt == null) {
            calculatedAt = Instant.now();
        }
        if (criterionContributions == null) {
            criterionContributions = new LinkedHashMap<>();
        }
    }
}
