package com.portfolio.finance.grpc;

import com.portfolio.contracts.fts.FileTransferServiceGrpc;
import com.portfolio.contracts.support.GrpcChannels;
import com.portfolio.contracts.support.GrpcServerLifecycle;
import io.grpc.ManagedChannel;
import io.opentelemetry.api.OpenTelemetry;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(FinanceGrpcProperties.class)
public class FinanceGrpcConfig {

    @Bean(destroyMethod = "shutdownNow")
    @Qualifier("fts")
    ManagedChannel ftsChannel(FinanceGrpcProperties properties, OpenTelemetry openTelemetry) {
        return GrpcChannels.open(properties.fts(), openTelemetry);
    }

    @Bean
    FileTransferServiceGrpc.FileTransferServiceBlockingStub fileStub(@Qualifier("fts") ManagedChannel ftsChannel) {
        return FileTransferServiceGrpc.newBlockingStub(ftsChannel);
    }

    @Bean
    GrpcServerLifecycle financeGrpcServer(
            FinanceGrpcProperties properties, FinanceGrpcService service, OpenTelemetry openTelemetry) {
        return new GrpcServerLifecycle(properties.port(), openTelemetry, service);
    }
}
