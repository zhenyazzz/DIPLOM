package com.portfolio.finance.grpc;

import com.portfolio.contracts.finance.FinanceServiceGrpc;
import com.portfolio.contracts.finance.GetPublishedSnapshotRequest;
import com.portfolio.contracts.finance.PublishedSnapshot;
import com.portfolio.finance.snapshot.FinancialSnapshotEntity;
import com.portfolio.finance.snapshot.PublishedSnapshotQuery;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import org.springframework.stereotype.Service;

@Service
public class FinanceGrpcService extends FinanceServiceGrpc.FinanceServiceImplBase {

    private final PublishedSnapshotQuery snapshots;

    public FinanceGrpcService(PublishedSnapshotQuery snapshots) {
        this.snapshots = snapshots;
    }

    @Override
    public void getPublishedSnapshot(
            GetPublishedSnapshotRequest request, StreamObserver<PublishedSnapshot> responseObserver) {
        try {
            FinancialSnapshotEntity snapshot = snapshots.latestVerified();
            PublishedSnapshot.Builder response = PublishedSnapshot.newBuilder()
                    .setId(snapshot.getId().toString())
                    .setFileId(snapshot.getFileId().toString())
                    .setSha256(snapshot.getSha256())
                    .setPublishedBy(snapshot.getPublishedBy().toString())
                    .setPublishedAt(snapshot.getPublishedAt().toString());
            if (snapshot.getLabel() != null) {
                response.setLabel(snapshot.getLabel());
            }
            if (snapshot.getDiscountRate() != null) {
                response.setDiscountRate(snapshot.getDiscountRate().toPlainString());
            }
            responseObserver.onNext(response.build());
            responseObserver.onCompleted();
        } catch (StatusRuntimeException ex) {
            responseObserver.onError(ex);
        }
    }
}
