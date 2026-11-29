package com.portfolio.gateway.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("gateway")
public record GatewayProperties(
        @Valid @NotNull @DefaultValue Cors cors,
        @Valid @NotNull @DefaultValue LoginRateLimit loginRateLimit,
        @NotBlank @DefaultValue("http://localhost:8080") String identityUrl,
        @Valid @NotNull @DefaultValue Grpc grpc) {

    public record Cors(@NotNull @DefaultValue("http://localhost:5173") List<String> allowedOrigins) {}

    public record LoginRateLimit(
            @Positive @DefaultValue("5") int capacity,
            @NotNull @DefaultValue("1m") Duration window) {}

    public record Grpc(
            @NotBlank @DefaultValue("localhost:9080") String identity,
            @NotBlank @DefaultValue("localhost:9084") String domain) {}
}
