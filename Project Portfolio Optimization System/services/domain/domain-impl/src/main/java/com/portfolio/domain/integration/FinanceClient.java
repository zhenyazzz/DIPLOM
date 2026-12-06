package com.portfolio.domain.integration;

import com.portfolio.contracts.finance.FinanceServiceGrpc;
import com.portfolio.contracts.finance.GetPublishedSnapshotRequest;
import com.portfolio.contracts.finance.PublishedSnapshot;
import com.portfolio.contracts.support.GrpcRetry;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class FinanceClient {

    private final FinanceServiceGrpc.FinanceServiceBlockingStub finance;

    public PublishedSnapshot publishedSnapshot() {
        return GrpcRetry.call(() -> finance
                .withDeadlineAfter(5, TimeUnit.SECONDS)
                .getPublishedSnapshot(GetPublishedSnapshotRequest.getDefaultInstance()));
    }
}
