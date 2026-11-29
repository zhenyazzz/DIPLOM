package com.portfolio.domain.grpc;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("domain.grpc")
public record DomainGrpcProperties(
        @DefaultValue("9084") int port,
        @DefaultValue("localhost:9081") String calc,
        @DefaultValue("localhost:9082") String finance,
        @DefaultValue("localhost:9083") String fts) {}
