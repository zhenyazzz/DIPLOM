package com.portfolio.common.security.trace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class TraceContextTest {

    @AfterEach
    void cleanup() {
        TraceContext.clear();
    }

    @Test
    void ensureGeneratesAndReusesTraceId() {
        String first = TraceContext.ensure();
        String second = TraceContext.ensure();
        assertNotNull(first);
        assertEquals(first, second);
    }

    @Test
    void installOverridesTraceId() {
        TraceContext.install("abc123");
        assertEquals("abc123", TraceContext.currentTraceId());
        TraceContext.clear();
        assertNull(TraceContext.currentTraceId());
    }

    @Test
    void newIdIsUnique() {
        assertNotEquals(TraceContext.newId(), TraceContext.newId());
    }
}
