package com.portfolio.common.security.trace;

import java.util.UUID;
import org.slf4j.MDC;

public final class TraceContext {

    public static final String MDC_TRACE_ID = "traceId";
    public static final String MDC_SPAN_ID = "spanId";
    public static final String HEADER_TRACE_ID = "X-Trace-Id";
    public static final String HEADER_CORRELATION_ID = "X-Correlation-Id";
    public static final String GRPC_TRACE_ID = "x-trace-id";
    public static final String KAFKA_HEADER_TRACE_ID = "traceId";

    private TraceContext() {}

    public static String currentTraceId() {
        return MDC.get(MDC_TRACE_ID);
    }

    public static String ensure() {
        String existing = currentTraceId();
        if (existing != null && !existing.isBlank()) {
            return existing;
        }
        String generated = newId();
        install(generated);
        return generated;
    }

    public static void install(String traceId) {
        if (traceId == null || traceId.isBlank()) {
            return;
        }
        MDC.put(MDC_TRACE_ID, traceId.trim());
        if (MDC.get(MDC_SPAN_ID) == null) {
            MDC.put(MDC_SPAN_ID, newId());
        }
    }

    public static void clear() {
        MDC.remove(MDC_TRACE_ID);
        MDC.remove(MDC_SPAN_ID);
    }

    public static String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
