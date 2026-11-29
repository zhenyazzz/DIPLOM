package com.portfolio.finance.web;

import com.portfolio.finance.api.FinanceApi;
import com.portfolio.finance.api.dto.ImportSessionResponse;
import com.portfolio.finance.api.dto.PublishImportRequest;
import com.portfolio.finance.api.dto.SnapshotResponse;
import com.portfolio.finance.imports.ImportService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
public class FinanceController implements FinanceApi {

    private final ImportService imports;

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public List<ImportSessionResponse> listImports() {
        return imports.list();
    }

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public ImportSessionResponse getImport(UUID id) {
        return imports.get(id);
    }

    @Override
    @PreAuthorize("hasAnyRole('EXPERT_ANALYST','ADMIN')")
    public ImportSessionResponse createImport(MultipartFile file, UUID budgetPeriodId) {
        return imports.create(file, budgetPeriodId);
    }

    @Override
    @PreAuthorize("hasAnyRole('EXPERT_ANALYST','ADMIN')")
    public SnapshotResponse publishImport(UUID id, PublishImportRequest request) {
        return imports.publish(id, request);
    }

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public List<SnapshotResponse> listSnapshots() {
        return imports.listSnapshots();
    }

    @Override
    @PreAuthorize("hasAnyRole('INITIATOR','EXPERT_ANALYST','DECISION_MAKER','ADMIN')")
    public SnapshotResponse getSnapshot(UUID id) {
        return imports.getSnapshot(id);
    }
}
