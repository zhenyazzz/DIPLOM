package com.portfolio.contracts.support;

import io.grpc.ClientInterceptor;
import io.grpc.ClientCall;
import io.grpc.ForwardingClientCall;
import io.grpc.ForwardingClientCallListener;
import io.grpc.ForwardingServerCall;
import io.grpc.ForwardingServerCallListener;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

public final class GrpcTrace {

    public static final String MDC_TRACE_ID = "traceId";
    public static final String MDC_SPAN_ID = "spanId";
    public static final String METADATA_TRACE_ID = "x-trace-id";

    private static final Metadata.Key<String> TRACE_METADATA =
            Metadata.Key.of(METADATA_TRACE_ID, Metadata.ASCII_STRING_MARSHALLER);
    private static final Logger log = LoggerFactory.getLogger(GrpcTrace.class);

    private GrpcTrace() {}

    public static ClientInterceptor clientInterceptor() {
        return new ClientInterceptor() {
            @Override
            public <ReqT, RespT> ClientCall<ReqT, RespT> interceptCall(
                    MethodDescriptor<ReqT, RespT> method, io.grpc.CallOptions callOptions, io.grpc.Channel next) {
                long started = System.nanoTime();
                String methodName = method.getFullMethodName();
                return new ForwardingClientCall.SimpleForwardingClientCall<>(next.newCall(method, callOptions)) {
                    @Override
                    public void start(Listener<RespT> responseListener, Metadata headers) {
                        String traceId = ensureTraceId();
                        headers.put(TRACE_METADATA, traceId);
                        super.start(
                                new ForwardingClientCallListener.SimpleForwardingClientCallListener<>(
                                        responseListener) {
                                    @Override
                                    public void onClose(Status status, Metadata trailers) {
                                        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
                                        log.info(
                                                "grpc client method={} status={} durationMs={}",
                                                methodName,
                                                status.getCode(),
                                                elapsedMs);
                                        super.onClose(status, trailers);
                                    }
                                },
                                headers);
                    }
                };
            }
        };
    }

    public static ServerInterceptor serverInterceptor() {
        return new ServerInterceptor() {
            @Override
            public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
                    ServerCall<ReqT, RespT> call, Metadata headers, ServerCallHandler<ReqT, RespT> next) {
                long started = System.nanoTime();
                String methodName = call.getMethodDescriptor().getFullMethodName();
                String incoming = headers.get(TRACE_METADATA);
                if (incoming == null || incoming.isBlank()) {
                    ensureTraceId();
                } else {
                    MDC.put(MDC_TRACE_ID, incoming.trim());
                    if (MDC.get(MDC_SPAN_ID) == null) {
                        MDC.put(MDC_SPAN_ID, newId());
                    }
                }
                ServerCall<ReqT, RespT> forwarding =
                        new ForwardingServerCall.SimpleForwardingServerCall<>(call) {};
                ServerCall.Listener<ReqT> listener = next.startCall(forwarding, headers);
                return new ForwardingServerCallListener.SimpleForwardingServerCallListener<>(listener) {
                    @Override
                    public void onComplete() {
                        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
                        log.info(
                                "grpc server method={} status=OK durationMs={}",
                                methodName,
                                elapsedMs);
                        try {
                            super.onComplete();
                        } finally {
                            clearTrace();
                        }
                    }

                    @Override
                    public void onCancel() {
                        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
                        log.warn(
                                "grpc server method={} status=CANCELLED durationMs={}",
                                methodName,
                                elapsedMs);
                        try {
                            super.onCancel();
                        } finally {
                            clearTrace();
                        }
                    }
                };
            }
        };
    }

    private static String ensureTraceId() {
        String existing = MDC.get(MDC_TRACE_ID);
        if (existing != null && !existing.isBlank()) {
            return existing;
        }
        String generated = newId();
        MDC.put(MDC_TRACE_ID, generated);
        MDC.put(MDC_SPAN_ID, newId());
        return generated;
    }

    private static void clearTrace() {
        MDC.remove(MDC_TRACE_ID);
        MDC.remove(MDC_SPAN_ID);
    }

    private static String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
