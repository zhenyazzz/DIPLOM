package com.portfolio.contracts.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.grpc.Status;
import org.junit.jupiter.api.Test;

class GrpcErrorsTest {

    @Test
    void classifiesTransientCodes() {
        assertTrue(GrpcErrors.isTransient(Status.Code.UNAVAILABLE));
        assertTrue(GrpcErrors.isTransient(Status.Code.DEADLINE_EXCEEDED));
        assertTrue(GrpcErrors.isTransient(Status.Code.RESOURCE_EXHAUSTED));
        assertFalse(GrpcErrors.isTransient(Status.Code.NOT_FOUND));
        assertFalse(GrpcErrors.isTransient(Status.Code.INVALID_ARGUMENT));
    }

    @Test
    void readsDescription() {
        assertEquals(
                "boom",
                GrpcErrors.description(Status.UNAVAILABLE.withDescription("boom").asRuntimeException()));
        assertEquals("", GrpcErrors.description(Status.UNAVAILABLE.asRuntimeException()));
    }
}
