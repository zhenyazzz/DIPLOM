package com.portfolio.calc.grpc;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("calc.grpc")
public record CalcGrpcProperties(@DefaultValue("9081") int port) {}
