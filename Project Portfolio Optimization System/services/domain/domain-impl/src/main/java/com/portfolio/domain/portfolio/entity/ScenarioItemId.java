package com.portfolio.domain.portfolio.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serial;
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
public class ScenarioItemId implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Column(name = "scenario_id", nullable = false)
    private UUID scenarioId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;
}
