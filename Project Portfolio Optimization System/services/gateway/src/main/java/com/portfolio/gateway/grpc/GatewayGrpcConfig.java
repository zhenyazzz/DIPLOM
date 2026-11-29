package com.portfolio.gateway.grpc;

import com.portfolio.contracts.domain.ProjectCatalogServiceGrpc;
import com.portfolio.contracts.identity.IdentityServiceGrpc;
import com.portfolio.contracts.support.GrpcChannels;
import com.portfolio.gateway.config.GatewayProperties;
import io.grpc.ManagedChannel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("!test")
public class GatewayGrpcConfig {

    @Bean(destroyMethod = "shutdownNow")
    @Qualifier("domain")
    ManagedChannel domainChannel(GatewayProperties properties) {
        return GrpcChannels.open(properties.grpc().domain());
    }

    @Bean(destroyMethod = "shutdownNow")
    @Qualifier("identity")
    ManagedChannel identityChannel(GatewayProperties properties) {
        return GrpcChannels.open(properties.grpc().identity());
    }

    @Bean
    ProjectCatalogServiceGrpc.ProjectCatalogServiceBlockingStub projectCatalogStub(
            @Qualifier("domain") ManagedChannel domainChannel) {
        return ProjectCatalogServiceGrpc.newBlockingStub(domainChannel);
    }

    @Bean
    IdentityServiceGrpc.IdentityServiceBlockingStub identityStub(
            @Qualifier("identity") ManagedChannel identityChannel) {
        return IdentityServiceGrpc.newBlockingStub(identityChannel);
    }
}
