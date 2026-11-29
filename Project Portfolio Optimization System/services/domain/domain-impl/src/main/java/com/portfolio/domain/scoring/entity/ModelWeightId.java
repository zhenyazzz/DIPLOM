package com.portfolio.domain.scoring.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class ModelWeightId implements Serializable {

    @Column(name = "model_id", nullable = false)
    private UUID modelId;

    @Column(name = "criterion_id", nullable = false)
    private UUID criterionId;
}
