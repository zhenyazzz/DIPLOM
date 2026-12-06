package com.portfolio.identity.grpc;

import com.portfolio.contracts.support.GrpcServerLifecycle;
import io.opentelemetry.api.OpenTelemetry;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(IdentityGrpcProperties.class)
public class IdentityGrpcConfig {

    @Bean
    GrpcServerLifecycle identityGrpcServer(
            IdentityGrpcProperties properties, IdentityGrpcService service, OpenTelemetry openTelemetry) {
        return new GrpcServerLifecycle(properties.port(), openTelemetry, service);
    }
}
