package com.portfolio.domain.scoring.entity;

import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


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
