package com.portfolio.notify.integration;

import com.portfolio.contracts.identity.IdentityServiceGrpc;
import com.portfolio.contracts.support.GrpcChannels;
import io.grpc.ManagedChannel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class NotifyGrpcConfig {

    @Bean(destroyMethod = "shutdownNow")
    ManagedChannel identityChannel(@Value("${notify.identity-grpc:localhost:9080}") String target) {
        return GrpcChannels.open(target);
    }

    @Bean
    IdentityServiceGrpc.IdentityServiceBlockingStub identityStub(ManagedChannel identityChannel) {
        return IdentityServiceGrpc.newBlockingStub(identityChannel);
    }
}
