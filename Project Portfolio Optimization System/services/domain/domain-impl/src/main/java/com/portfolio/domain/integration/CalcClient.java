package com.portfolio.domain.integration;

import com.portfolio.contracts.calc.CalcServiceGrpc;
import com.portfolio.contracts.calc.OptimizeBinaryRequest;
import com.portfolio.contracts.calc.OptimizeBinaryResponse;
import com.portfolio.contracts.calc.SawRequest;
import com.portfolio.contracts.calc.SawResponse;
import com.portfolio.contracts.support.GrpcRetry;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CalcClient {

    private final CalcServiceGrpc.CalcServiceBlockingStub calc;

    public SawResponse score(SawRequest request) {
        return GrpcRetry.call(() -> calc.withDeadlineAfter(10, TimeUnit.SECONDS).scoreSaw(request));
    }

    public OptimizeBinaryResponse optimize(OptimizeBinaryRequest request) {
        return GrpcRetry.call(() -> calc.withDeadlineAfter(10, TimeUnit.SECONDS).optimizeBinary(request));
    }
}
