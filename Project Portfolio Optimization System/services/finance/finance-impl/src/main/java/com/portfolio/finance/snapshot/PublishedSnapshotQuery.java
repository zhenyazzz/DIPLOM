package com.portfolio.finance.snapshot;

import com.portfolio.contracts.fts.FileId;
import com.portfolio.contracts.fts.FileMetadata;
import com.portfolio.contracts.fts.FileTransferServiceGrpc;
import io.grpc.Status;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PublishedSnapshotQuery {

    private final FinancialSnapshotRepository snapshots;
    private final FileTransferServiceGrpc.FileTransferServiceBlockingStub files;

    public PublishedSnapshotQuery(
            FinancialSnapshotRepository snapshots,
            FileTransferServiceGrpc.FileTransferServiceBlockingStub files) {
        this.snapshots = snapshots;
        this.files = files;
    }

    @Transactional(readOnly = true)
    public FinancialSnapshotEntity latestVerified() {
        FinancialSnapshotEntity snapshot = snapshots
                .findFirstByOrderByPublishedAtDesc()
                .orElseThrow(() -> Status.NOT_FOUND.withDescription("SNAPSHOT_NOT_FOUND").asRuntimeException());
        FileMetadata metadata = files.withDeadlineAfter(5, TimeUnit.SECONDS)
                .getMetadata(FileId.newBuilder().setId(snapshot.getFileId().toString()).build());
        if (!snapshot.getSha256().equalsIgnoreCase(metadata.getSha256())) {
            throw Status.FAILED_PRECONDITION.withDescription("SNAPSHOT_FILE_MISMATCH").asRuntimeException();
        }
        return snapshot;
    }
}
