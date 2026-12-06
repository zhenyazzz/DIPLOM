package com.portfolio.contracts.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class GrpcRetryTest {

    @Test
    void succeedsOnFirstAttempt() {
        assertEquals("ok", GrpcRetry.call(() -> "ok"));
    }

    @Test
    void retriesUnavailableThenSucceeds() {
        AtomicInteger attempts = new AtomicInteger();
        String result = GrpcRetry.call(() -> {
            if (attempts.incrementAndGet() == 1) {
                throw Status.UNAVAILABLE.asRuntimeException();
            }
            return "recovered";
        });
        assertEquals("recovered", result);
        assertEquals(2, attempts.get());
    }

    @Test
    void doesNotRetryNotFound() {
        AtomicInteger attempts = new AtomicInteger();
        StatusRuntimeException thrown = assertThrows(StatusRuntimeException.class, () -> GrpcRetry.call(() -> {
            attempts.incrementAndGet();
            throw Status.NOT_FOUND.asRuntimeException();
        }));
        assertEquals(Status.Code.NOT_FOUND, thrown.getStatus().getCode());
        assertEquals(1, attempts.get());
    }

    @Test
    void exhaustsAttemptsAndRethrowsLastError() {
        AtomicInteger attempts = new AtomicInteger();
        StatusRuntimeException last = Status.DEADLINE_EXCEEDED.withDescription("slow").asRuntimeException();
        StatusRuntimeException thrown = assertThrows(StatusRuntimeException.class, () -> GrpcRetry.call(() -> {
            attempts.incrementAndGet();
            throw last;
        }));
        assertSame(last, thrown);
        assertEquals(3, attempts.get());
    }

    @Test
    void retriesResourceExhaustedThenSucceeds() {
        AtomicInteger attempts = new AtomicInteger();
        String result = GrpcRetry.call(() -> {
            if (attempts.incrementAndGet() == 1) {
                throw Status.RESOURCE_EXHAUSTED.asRuntimeException();
            }
            return "ok";
        });
        assertEquals("ok", result);
        assertEquals(2, attempts.get());
    }
}
