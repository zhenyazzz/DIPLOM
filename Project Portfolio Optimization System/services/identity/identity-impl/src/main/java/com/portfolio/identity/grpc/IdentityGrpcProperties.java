package com.portfolio.identity.grpc;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("identity.grpc")
public record IdentityGrpcProperties(@DefaultValue("9080") int port) {}
