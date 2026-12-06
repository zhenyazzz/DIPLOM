package com.portfolio.fts.grpc;

import com.portfolio.contracts.support.GrpcServerLifecycle;
import io.opentelemetry.api.OpenTelemetry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FileTransferGrpcConfig {

    @Bean
    GrpcServerLifecycle fileGrpcServer(
            FtsGrpcProperties properties, FileTransferGrpcService service, OpenTelemetry openTelemetry) {
        return new GrpcServerLifecycle(properties.port(), openTelemetry, service);
    }
}
