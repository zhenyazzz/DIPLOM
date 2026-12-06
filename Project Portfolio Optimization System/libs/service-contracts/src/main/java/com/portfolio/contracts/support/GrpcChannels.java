package com.portfolio.contracts.support;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.grpc.v1_6.GrpcTelemetry;

public final class GrpcChannels {

    public static final int MAX_MESSAGE_BYTES = 64 * 1024 * 1024;

    private GrpcChannels() {}

    public static ManagedChannel open(String target, OpenTelemetry openTelemetry) {
        GrpcTelemetry telemetry = GrpcTelemetry.create(openTelemetry);
        return ManagedChannelBuilder.forTarget(target)
                .usePlaintext()
                .maxInboundMessageSize(MAX_MESSAGE_BYTES)
                .intercept(telemetry.createClientInterceptor())
                .build();
    }
}
