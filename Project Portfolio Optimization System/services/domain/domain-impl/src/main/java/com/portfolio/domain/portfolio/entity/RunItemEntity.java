package com.portfolio.domain.portfolio.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "run_items", schema = "domain")
@Getter
@Setter
@NoArgsConstructor
public class RunItemEntity {

    @EmbeddedId
    private RunItemId id;

    @Column(nullable = false)
    private boolean selected;

    @Column(nullable = false, precision = 14, scale = 10)
    private BigDecimal score;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal cost;

    @Column(name = "selection_reason")
    private String selectionReason;
}
