package com.portfolio.domain.scoring.entity;

import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * One entry of {@code project_scores.criterion_contributions}:
 * {@code { "CODE": { "raw", "normalized", "weight", "contribution" } }}.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CriterionContributionDocument {

    private BigDecimal raw;
    private BigDecimal normalized;
    private BigDecimal weight;
    private BigDecimal contribution;
}
