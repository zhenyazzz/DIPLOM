package com.portfolio.domain.grpc;

import com.portfolio.contracts.support.GrpcChannels;
import com.portfolio.contracts.support.GrpcServerLifecycle;
import io.grpc.ManagedChannel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(DomainGrpcProperties.class)
public class DomainGrpcConfig {

    @Bean(destroyMethod = "shutdownNow")
    @Qualifier("calc")
    ManagedChannel calcChannel(DomainGrpcProperties properties) {
        return GrpcChannels.open(properties.calc());
    }

    @Bean(destroyMethod = "shutdownNow")
    @Qualifier("finance")
    ManagedChannel financeChannel(DomainGrpcProperties properties) {
        return GrpcChannels.open(properties.finance());
    }

    @Bean(destroyMethod = "shutdownNow")
    @Qualifier("fts")
    ManagedChannel ftsChannel(DomainGrpcProperties properties) {
        return GrpcChannels.open(properties.fts());
    }

    @Bean
    GrpcServerLifecycle domainGrpcServer(DomainGrpcProperties properties, ProjectCatalogGrpcService catalog) {
        return new GrpcServerLifecycle(properties.port(), catalog);
    }
}
