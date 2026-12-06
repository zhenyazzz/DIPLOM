package com.portfolio.contracts.support;

import io.grpc.BindableService;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.context.SmartLifecycle;

public final class GrpcServerLifecycle implements SmartLifecycle {

    private final int port;
    private final List<BindableService> services;
    private Server server;
    private boolean running;

    public GrpcServerLifecycle(int port, BindableService... services) {
        this.port = port;
        this.services = List.of(services);
    }

    @Override
    public void start() {
        ServerBuilder<?> builder = ServerBuilder.forPort(port)
                .maxInboundMessageSize(GrpcChannels.MAX_MESSAGE_BYTES)
                .intercept(GrpcTrace.serverInterceptor());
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
