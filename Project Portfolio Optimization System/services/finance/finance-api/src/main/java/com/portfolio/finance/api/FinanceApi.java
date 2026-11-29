package com.portfolio.finance.api;

import com.portfolio.finance.api.dto.ImportSessionResponse;
import com.portfolio.finance.api.dto.PublishImportRequest;
import com.portfolio.finance.api.dto.SnapshotResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.multipart.MultipartFile;

/**
 * Finance import and snapshot contract ({@code /api/v1/finance}).
 * Bytes go to FTS; this service parses CSV, stores cash flows and publishes an immutable snapshot.
 */
@RequestMapping("/api/v1/finance")
public interface FinanceApi {

    @GetMapping("/imports")
    List<ImportSessionResponse> listImports();

    @GetMapping("/imports/{id}")
    ImportSessionResponse getImport(@PathVariable UUID id);

    @PostMapping(value = "/imports", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    ImportSessionResponse createImport(
            @RequestPart("file") MultipartFile file, @RequestParam(required = false) UUID budgetPeriodId);

    @PostMapping("/imports/{id}/publish")
    SnapshotResponse publishImport(@PathVariable UUID id, @Valid @RequestBody PublishImportRequest request);

    @GetMapping("/snapshots")
    List<SnapshotResponse> listSnapshots();

    @GetMapping("/snapshots/{id}")
    SnapshotResponse getSnapshot(@PathVariable UUID id);
}
