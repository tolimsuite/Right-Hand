package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.web.RequestContext;
import cn.tolim.righthand.communal.web.RequestContextHolder;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestContextFilterTest {

    private static final String UUID_PATTERN =
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final RequestContextFilter filter = new RequestContextFilter();

    @Test
    void usesTheRequestIdHeaderAsTraceId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/apis/right-hand.tolim.cn/v1/tasks");
        request.addHeader(RequestContextFilter.REQUEST_ID_HEADER, "trace-123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<RequestContext> seen = new AtomicReference<>();

        filter.doFilter(request, response, chain(seen));

        assertEquals("trace-123", seen.get().traceId());
        assertEquals("trace-123", response.getHeader(RequestContextFilter.TRACE_ID_HEADER));
        assertTrue(RequestContextHolder.currentOrEmpty().isEmpty());
    }

    @Test
    void generatesATraceIdWithoutARequestIdHeader() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<RequestContext> seen = new AtomicReference<>();

        filter.doFilter(new MockHttpServletRequest("GET", "/apis/right-hand.tolim.cn/v1/tasks"), response, chain(seen));

        assertTrue(seen.get().traceId().matches(UUID_PATTERN));
        assertEquals(seen.get().traceId(), response.getHeader(RequestContextFilter.TRACE_ID_HEADER));
    }

    @Test
    void replacesAnUnsafeRequestId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/apis/right-hand.tolim.cn/v1/tasks");
        request.addHeader(RequestContextFilter.REQUEST_ID_HEADER, "trace 123\r\nX-Injected: true");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<RequestContext> seen = new AtomicReference<>();

        filter.doFilter(request, response, chain(seen));

        assertTrue(seen.get().traceId().matches(UUID_PATTERN));
        assertNotEquals("trace 123\r\nX-Injected: true", response.getHeader(RequestContextFilter.TRACE_ID_HEADER));
        assertEquals(seen.get().traceId(), response.getHeader(RequestContextFilter.TRACE_ID_HEADER));
    }

    @Test
    void acceptsAnIncomingTraceIdHeaderAndPublishesItToTheMdc() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/apis/right-hand.tolim.cn/v1/tasks");
        request.addHeader(RequestContextFilter.TRACE_ID_HEADER, "trace-456");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<RequestContext> seen = new AtomicReference<>();
        AtomicReference<String> mdcTrace = new AtomicReference<>();

        filter.doFilter(request, response, new MockFilterChain(new HttpServlet() {
            @Override
            protected void service(HttpServletRequest req, HttpServletResponse res) {
                seen.set(RequestContextHolder.current());
                mdcTrace.set(MDC.get("traceId"));
            }
        }));

        assertEquals("trace-456", seen.get().traceId());
        assertEquals("trace-456", mdcTrace.get());
        assertEquals("trace-456", response.getHeader(RequestContextFilter.TRACE_ID_HEADER));
        assertNull(MDC.get("traceId"));
    }

    @Test
    void keepsAnAlreadyOpenContextForANestedDispatch() throws Exception {
        RequestContextHolder.open(RequestContext.of("outer-trace"));
        try {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/apis/right-hand.tolim.cn/v1/tasks");
            request.addHeader(RequestContextFilter.REQUEST_ID_HEADER, "inner-trace");
            MockHttpServletResponse response = new MockHttpServletResponse();
            AtomicReference<RequestContext> seen = new AtomicReference<>();

            filter.doFilter(request, response, chain(seen));

            assertEquals("outer-trace", seen.get().traceId());
            assertEquals("outer-trace", RequestContextHolder.current().traceId());
            assertNull(response.getHeader(RequestContextFilter.TRACE_ID_HEADER));
        } finally {
            RequestContextHolder.clear();
        }
    }

    private static MockFilterChain chain(AtomicReference<RequestContext> seen) {
        return new MockFilterChain(new HttpServlet() {
            @Override
            protected void service(HttpServletRequest request, HttpServletResponse response) {
                seen.set(RequestContextHolder.current());
            }
        });
    }
}
