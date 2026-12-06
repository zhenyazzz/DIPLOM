package com.portfolio.contracts.support;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.util.function.Supplier;

/**
 * Bounded sync retry for transient gRPC failures on blocking stubs.
 * Deadlines stay on each attempt; this helper only re-invokes the call.
 */
public final class GrpcRetry {

    public static final int DEFAULT_MAX_ATTEMPTS = 3;

    private static final long[] BACKOFF_MILLIS = {100L, 200L};

    private GrpcRetry() {}

    public static <T> T call(Supplier<T> action) {
        return call(DEFAULT_MAX_ATTEMPTS, action);
    }

    public static <T> T call(int maxAttempts, Supplier<T> action) {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be >= 1");
        }
        StatusRuntimeException last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return action.get();
            } catch (StatusRuntimeException ex) {
                last = ex;
                if (!isRetryable(ex.getStatus().getCode()) || attempt == maxAttempts) {
                    throw ex;
                }
                sleep(BACKOFF_MILLIS[Math.min(attempt - 1, BACKOFF_MILLIS.length - 1)]);
            }
        }
        throw last != null ? last : Status.INTERNAL.withDescription("retry exhausted").asRuntimeException();
    }

    public static void run(Runnable action) {
        call(() -> {
            action.run();
            return null;
        });
    }

    static boolean isRetryable(Status.Code code) {
        return code == Status.Code.UNAVAILABLE
                || code == Status.Code.DEADLINE_EXCEEDED
                || code == Status.Code.RESOURCE_EXHAUSTED;
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw Status.CANCELLED
                    .withDescription("Interrupted during gRPC retry backoff")
                    .withCause(interrupted)
                    .asRuntimeException();
        }
    }
}
