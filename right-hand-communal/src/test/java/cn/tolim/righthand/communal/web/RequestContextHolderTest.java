package cn.tolim.righthand.communal.web;

import cn.tolim.righthand.communal.error.BizException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestContextHolderTest {

    @AfterEach
    void clearContext() {
        RequestContextHolder.clear();
    }

    @Test
    void opensReadsAndClearsContext() {
        RequestContextHolder.open(RequestContext.of("trace-1"));
        assertEquals("trace-1", RequestContextHolder.current().traceId());
        assertThrows(IllegalStateException.class,
                () -> RequestContextHolder.open(RequestContext.of("trace-2")));
        RequestContextHolder.clear();
        assertTrue(RequestContextHolder.currentOrEmpty().isEmpty());
        assertThrows(IllegalStateException.class, RequestContextHolder::current);
    }

    @Test
    void keepsContextPerThread() throws InterruptedException {
        RequestContextHolder.open(RequestContext.of("trace-main"));
        AtomicReference<RequestContext> seen = new AtomicReference<>();
        Thread worker = new Thread(() -> seen.set(RequestContextHolder.currentOrEmpty().orElse(null)));
        worker.start();
        worker.join();
        assertNull(seen.get());
        assertEquals("trace-main", RequestContextHolder.current().traceId());
    }

    @Test
    void rejectsBlankTraceId() {
        assertThrows(BizException.class, () -> RequestContext.of(" "));
        assertThrows(BizException.class, () -> new RequestContext("trace-1", " ", null, null));
        assertThrows(NullPointerException.class, () -> RequestContextHolder.open(null));
    }
}
