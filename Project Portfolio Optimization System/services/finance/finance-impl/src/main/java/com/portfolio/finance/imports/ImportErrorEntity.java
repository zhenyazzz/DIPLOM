package com.portfolio.finance.imports;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "import_errors", schema = "finance")
@Getter
@Setter
@NoArgsConstructor
public class ImportErrorEntity {

    @Id
    private UUID id;

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "row_no")
    private Integer rowNo;

    @Column(name = "column_name", length = 80)
    private String columnName;

    @Column(nullable = false, length = 80)
    private String code;

    @Column(nullable = false)
    private String message;
}
