package com.portfolio.calc.grpc;

import com.portfolio.contracts.support.GrpcServerLifecycle;
import io.opentelemetry.api.OpenTelemetry;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(CalcGrpcProperties.class)
public class CalcGrpcConfig {

    @Bean
    GrpcServerLifecycle calcGrpcServer(
            CalcGrpcProperties properties, CalcGrpcService service, OpenTelemetry openTelemetry) {
        return new GrpcServerLifecycle(properties.port(), openTelemetry, service);
    }
}
