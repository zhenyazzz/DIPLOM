package com.portfolio.notify.integration;

import com.portfolio.contracts.identity.IdentityServiceGrpc;
import com.portfolio.contracts.support.GrpcChannels;
import io.grpc.ManagedChannel;
import io.opentelemetry.api.OpenTelemetry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class NotifyGrpcConfig {

    @Bean(destroyMethod = "shutdownNow")
    ManagedChannel identityChannel(
            @Value("${notify.identity-grpc:localhost:9080}") String target, OpenTelemetry openTelemetry) {
        return GrpcChannels.open(target, openTelemetry);
    }

    @Bean
    IdentityServiceGrpc.IdentityServiceBlockingStub identityStub(ManagedChannel identityChannel) {
        return IdentityServiceGrpc.newBlockingStub(identityChannel);
    }
}
