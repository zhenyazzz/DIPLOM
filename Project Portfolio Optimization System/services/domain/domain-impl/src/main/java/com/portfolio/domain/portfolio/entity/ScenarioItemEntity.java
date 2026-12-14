package com.portfolio.domain.portfolio.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "scenario_items", schema = "domain")
@Getter
@Setter
@NoArgsConstructor
public class ScenarioItemEntity {

    @EmbeddedId
    private ScenarioItemId id;

    @Column(name = "selection_flag", nullable = false, length = 20)
    private String selectionFlag;

    @Column(name = "added_by", nullable = false)
    private UUID addedBy;

    @Column(name = "added_at", nullable = false)
    private Instant addedAt;

    @PrePersist
    void onCreate() {
        if (addedAt == null) {
            addedAt = Instant.now();
        }
        if (selectionFlag == null) {
            selectionFlag = "CANDIDATE";
        }
    }
}
