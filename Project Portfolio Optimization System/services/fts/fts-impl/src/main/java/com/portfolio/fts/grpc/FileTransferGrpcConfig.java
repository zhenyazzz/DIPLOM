package com.portfolio.fts.grpc;

import com.portfolio.contracts.support.GrpcServerLifecycle;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FileTransferGrpcConfig {

    @Bean
    GrpcServerLifecycle fileGrpcServer(FtsGrpcProperties properties, FileTransferGrpcService service) {
        return new GrpcServerLifecycle(properties.port(), service);
    }
}
