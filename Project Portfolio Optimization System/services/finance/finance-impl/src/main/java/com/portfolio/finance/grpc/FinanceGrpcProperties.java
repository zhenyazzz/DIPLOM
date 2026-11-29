package com.portfolio.finance.grpc;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("finance.grpc")
public record FinanceGrpcProperties(
        @DefaultValue("9082") int port, @DefaultValue("localhost:9083") String fts) {}
