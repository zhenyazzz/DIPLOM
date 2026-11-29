package com.portfolio.domain.integration;

import com.portfolio.contracts.calc.CalcServiceGrpc;
import com.portfolio.contracts.calc.OptimizeBinaryRequest;
import com.portfolio.contracts.calc.OptimizeBinaryResponse;
import com.portfolio.contracts.calc.SawRequest;
import com.portfolio.contracts.calc.SawResponse;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
public class CalcClient {

    private final CalcServiceGrpc.CalcServiceBlockingStub calc;

    public CalcClient(@Qualifier("calc") io.grpc.ManagedChannel calcChannel) {
        this.calc = CalcServiceGrpc.newBlockingStub(calcChannel);
    }

    public SawResponse score(SawRequest request) {
        return calc.withDeadlineAfter(10, TimeUnit.SECONDS).scoreSaw(request);
    }

    public OptimizeBinaryResponse optimize(OptimizeBinaryRequest request) {
        return calc.withDeadlineAfter(10, TimeUnit.SECONDS).optimizeBinary(request);
    }
}
