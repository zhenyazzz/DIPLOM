package com.portfolio.domain.scoring.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "criteria", schema = "domain")
@Getter
@Setter
@NoArgsConstructor
public class CriterionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 60)
    private String code;

    @Column(nullable = false, length = 160)
    private String name;

    @Column
    private String description;

    @Column(name = "value_type", nullable = false, length = 20)
    private String valueType;

    @Column(length = 40)
    private String unit;

    @Column(nullable = false, length = 3)
    private String direction;

    @Column(nullable = false, length = 20)
    private String source;

    @Column(name = "normalization_method", nullable = false, length = 20)
    private String normalizationMethod;

    @Column(name = "is_mandatory", nullable = false)
    private boolean mandatory = true;

    @Column(name = "min_allowed", precision = 19, scale = 6)
    private BigDecimal minAllowed;

    @Column(name = "max_allowed", precision = 19, scale = 6)
    private BigDecimal maxAllowed;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
