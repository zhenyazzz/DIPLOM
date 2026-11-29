package com.portfolio.finance.snapshot;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "cash_flows", schema = "finance")
@Getter
@Setter
@NoArgsConstructor
public class CashFlowEntity {

    @Id
    private UUID id;

    @Column(name = "snapshot_id", nullable = false)
    private UUID snapshotId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "period_index", nullable = false)
    private int periodIndex;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;
}
