package com.portfolio.domain.integration;

import com.portfolio.contracts.finance.FinanceServiceGrpc;
import com.portfolio.contracts.finance.GetPublishedSnapshotRequest;
import com.portfolio.contracts.finance.PublishedSnapshot;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
public class FinanceClient {

    private final FinanceServiceGrpc.FinanceServiceBlockingStub finance;

    public FinanceClient(@Qualifier("finance") io.grpc.ManagedChannel financeChannel) {
        this.finance = FinanceServiceGrpc.newBlockingStub(financeChannel);
    }

    public PublishedSnapshot publishedSnapshot() {
        return finance.withDeadlineAfter(5, TimeUnit.SECONDS)
                .getPublishedSnapshot(GetPublishedSnapshotRequest.getDefaultInstance());
    }
}
