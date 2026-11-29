package com.portfolio.fts.grpc;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("fts.grpc")
public record FtsGrpcProperties(@DefaultValue("9083") int port) {}
