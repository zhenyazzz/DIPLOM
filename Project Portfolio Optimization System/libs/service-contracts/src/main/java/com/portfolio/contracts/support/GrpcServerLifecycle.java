package com.portfolio.contracts.support;

import io.grpc.BindableService;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.grpc.v1_6.GrpcTelemetry;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.context.SmartLifecycle;

public final class GrpcServerLifecycle implements SmartLifecycle {

    private final int port;
    private final OpenTelemetry openTelemetry;
    private final List<BindableService> services;
    private Server server;
    private boolean running;

    public GrpcServerLifecycle(int port, OpenTelemetry openTelemetry, BindableService... services) {
        this.port = port;
        this.openTelemetry = openTelemetry;
        this.services = List.of(services);
    }

    @Override
    public void start() {
        ServerBuilder<?> builder = ServerBuilder.forPort(port)
                .maxInboundMessageSize(GrpcChannels.MAX_MESSAGE_BYTES)
                .intercept(GrpcTelemetry.create(openTelemetry).createServerInterceptor());
        for (BindableService service : services) {
            builder.addService(service);
        }
        try {
            server = builder.build().start();
        } catch (IOException ex) {
            throw new IllegalStateException("gRPC server failed to start on port " + port, ex);
        }
        running = true;
    }

    @Override
    public void stop() {
        if (server != null) {
            server.shutdown();
            try {
                server.awaitTermination(3, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                server.shutdownNow();
            }
        }
        running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}
