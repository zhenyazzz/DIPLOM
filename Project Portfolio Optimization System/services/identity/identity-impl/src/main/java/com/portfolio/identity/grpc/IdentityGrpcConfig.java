package com.portfolio.identity.grpc;

import com.portfolio.contracts.support.GrpcServerLifecycle;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(IdentityGrpcProperties.class)
public class IdentityGrpcConfig {

    @Bean
    GrpcServerLifecycle identityGrpcServer(IdentityGrpcProperties properties, IdentityGrpcService service) {
        return new GrpcServerLifecycle(properties.port(), service);
    }
}
