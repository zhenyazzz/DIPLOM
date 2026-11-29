package com.portfolio.domain.scoring.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "model_weights", schema = "domain")
@Getter
@Setter
@NoArgsConstructor
public class ModelWeightEntity {

    @EmbeddedId
    private ModelWeightId id;

    @Column(nullable = false, precision = 12, scale = 8)
    private BigDecimal weight;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "fixed_min", precision = 19, scale = 6)
    private BigDecimal fixedMin;

    @Column(name = "fixed_max", precision = 19, scale = 6)
    private BigDecimal fixedMax;
}
