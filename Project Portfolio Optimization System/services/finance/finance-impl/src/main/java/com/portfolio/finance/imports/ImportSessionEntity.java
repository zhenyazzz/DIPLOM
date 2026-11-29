package com.portfolio.finance.imports;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "import_sessions", schema = "finance")
@Getter
@Setter
@NoArgsConstructor
public class ImportSessionEntity {

    @Id
    private UUID id;

    @Column(name = "file_id", nullable = false)
    private UUID fileId;

    @Column(nullable = false, length = 64)
    private String sha256;

    @Column(nullable = false, length = 40)
    private String status;

    @Column(name = "uploaded_by", nullable = false)
    private UUID uploadedBy;

    @Column(name = "budget_period_id")
    private UUID budgetPeriodId;

    @Column(name = "row_count")
    private Integer rowCount;

    @Column(name = "error_count")
    private Integer errorCount;

    @Column(name = "published_snapshot_id")
    private UUID publishedSnapshotId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
