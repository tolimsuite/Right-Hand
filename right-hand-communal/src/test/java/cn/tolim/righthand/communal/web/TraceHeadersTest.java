package cn.tolim.righthand.communal.web;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TraceHeadersTest {

    @Test
    void traceHeadersUseTheWireNamesSharedWithTheAiPlane() {
        assertEquals("X-Trace-Id", TraceHeaders.TRACE_ID);
        assertEquals("X-Request-Id", TraceHeaders.REQUEST_ID);
    }
}
