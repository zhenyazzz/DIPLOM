package com.portfolio.calc.grpc;

import com.portfolio.contracts.support.GrpcServerLifecycle;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(CalcGrpcProperties.class)
public class CalcGrpcConfig {

    @Bean
    GrpcServerLifecycle calcGrpcServer(CalcGrpcProperties properties, CalcGrpcService service) {
        return new GrpcServerLifecycle(properties.port(), service);
    }
}
