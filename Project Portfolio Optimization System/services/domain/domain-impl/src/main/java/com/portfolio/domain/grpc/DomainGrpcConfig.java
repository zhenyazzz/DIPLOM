package com.portfolio.domain.grpc;

import com.portfolio.contracts.calc.CalcServiceGrpc;
import com.portfolio.contracts.finance.FinanceServiceGrpc;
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
@EnableConfigurationProperties(DomainGrpcProperties.class)
public class DomainGrpcConfig {

    @Bean(destroyMethod = "shutdownNow")
    @Qualifier("calc")
    ManagedChannel calcChannel(DomainGrpcProperties properties, OpenTelemetry openTelemetry) {
        return GrpcChannels.open(properties.calc(), openTelemetry);
    }

    @Bean(destroyMethod = "shutdownNow")
    @Qualifier("finance")
    ManagedChannel financeChannel(DomainGrpcProperties properties, OpenTelemetry openTelemetry) {
        return GrpcChannels.open(properties.finance(), openTelemetry);
    }

    @Bean(destroyMethod = "shutdownNow")
    @Qualifier("fts")
    ManagedChannel ftsChannel(DomainGrpcProperties properties, OpenTelemetry openTelemetry) {
        return GrpcChannels.open(properties.fts(), openTelemetry);
    }

    @Bean
    CalcServiceGrpc.CalcServiceBlockingStub calcStub(@Qualifier("calc") ManagedChannel calcChannel) {
        return CalcServiceGrpc.newBlockingStub(calcChannel);
    }

    @Bean
    FinanceServiceGrpc.FinanceServiceBlockingStub financeStub(
            @Qualifier("finance") ManagedChannel financeChannel) {
        return FinanceServiceGrpc.newBlockingStub(financeChannel);
    }

    @Bean
    FileTransferServiceGrpc.FileTransferServiceBlockingStub fileStub(
            @Qualifier("fts") ManagedChannel ftsChannel) {
        return FileTransferServiceGrpc.newBlockingStub(ftsChannel);
    }

    @Bean
    GrpcServerLifecycle domainGrpcServer(
            DomainGrpcProperties properties, ProjectCatalogGrpcService catalog, OpenTelemetry openTelemetry) {
        return new GrpcServerLifecycle(properties.port(), openTelemetry, catalog);
    }
}
