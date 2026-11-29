package com.portfolio.finance.snapshot;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "financial_snapshots", schema = "finance")
@Getter
@Setter
@NoArgsConstructor
public class FinancialSnapshotEntity {

    @Id
    private UUID id;

    @Column(name = "source_session_id", nullable = false)
    private UUID sourceSessionId;

    @Column(name = "file_id", nullable = false)
    private UUID fileId;

    @Column(nullable = false, length = 64)
    private String sha256;

    @Column(name = "published_by", nullable = false)
    private UUID publishedBy;

    @Column(name = "published_at", nullable = false)
    private Instant publishedAt;

    @Column(name = "discount_rate", precision = 12, scale = 6)
    private BigDecimal discountRate;

    @Column(length = 200)
    private String label;
}
