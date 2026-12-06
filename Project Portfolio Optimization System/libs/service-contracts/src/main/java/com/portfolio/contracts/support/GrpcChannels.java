package com.portfolio.contracts.support;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;

public final class GrpcChannels {

    public static final int MAX_MESSAGE_BYTES = 64 * 1024 * 1024;

    private GrpcChannels() {}

    public static ManagedChannel open(String target) {
        return ManagedChannelBuilder.forTarget(target)
                .usePlaintext()
                .maxInboundMessageSize(MAX_MESSAGE_BYTES)
                .intercept(GrpcTrace.clientInterceptor())
                .build();
    }
}
