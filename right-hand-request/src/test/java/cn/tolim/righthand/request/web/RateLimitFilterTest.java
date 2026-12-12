package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.web.RequestContext;
import cn.tolim.righthand.communal.web.RequestContextHolder;
import cn.tolim.righthand.ops.SlidingWindowRateLimiter;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateLimitFilterTest {

    private static final int LIMIT = 2;
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-12T00:00:00Z"), ZoneOffset.UTC);

    private final RateLimitFilter filter = new RateLimitFilter(
            new SlidingWindowRateLimiter(LIMIT, Duration.ofMinutes(1), CLOCK), new ObjectMapper());

    @Test
    void rejectsTheThirdTaskCreationWithinTheWindow() throws Exception {
        assertTrue(dispatch(taskCreation()).chainInvoked());
        assertTrue(dispatch(taskCreation()).chainInvoked());

        DispatchResult rejected = dispatch(taskCreation());

        assertFalse(rejected.chainInvoked());
        assertEquals(429, rejected.response().getStatus());
        assertEquals("COMMUNAL_1010", JsonPath.read(rejected.response().getContentAsString(), "$.code"));
        assertTrue(rejected.response().getContentType().startsWith("application/json"));
    }

    @Test
    void doesNotLimitReads() throws Exception {
        assertTrue(dispatch(readTasks()).chainInvoked());
        assertTrue(dispatch(readTasks()).chainInvoked());
        assertTrue(dispatch(readTasks()).chainInvoked());
    }

    @Test
    void doesNotLimitOtherPaths() throws Exception {
        assertTrue(dispatch(canvasCreation()).chainInvoked());
        assertTrue(dispatch(canvasCreation()).chainInvoked());
        assertTrue(dispatch(canvasCreation()).chainInvoked());
    }

    @Test
    void includesTheOpenRequestTrace() throws Exception {
        RequestContextHolder.open(RequestContext.of("trace-1"));
        try {
            dispatch(taskCreation());
            dispatch(taskCreation());
            DispatchResult rejected = dispatch(taskCreation());

            assertEquals(429, rejected.response().getStatus());
            assertEquals("trace-1", JsonPath.read(rejected.response().getContentAsString(), "$.traceId"));
        } finally {
            RequestContextHolder.clear();
        }
    }

    private DispatchResult dispatch(MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean passed = new AtomicBoolean();
        filter.doFilter(request, response, new MockFilterChain(new HttpServlet() {
            @Override
            protected void service(HttpServletRequest req, HttpServletResponse res) {
                passed.set(true);
            }
        }));
        return new DispatchResult(response, passed.get());
    }

    private static MockHttpServletRequest taskCreation() {
        return request("POST", "/apis/right-hand.tolim.cn/v1/tasks");
    }

    private static MockHttpServletRequest canvasCreation() {
        return request("POST", "/apis/right-hand.tolim.cn/v1/canvases");
    }

    private static MockHttpServletRequest readTasks() {
        return request("GET", "/apis/right-hand.tolim.cn/v1/tasks");
    }

    private static MockHttpServletRequest request(String method, String path) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr("10.0.0.1");
        return request;
    }

    private record DispatchResult(MockHttpServletResponse response, boolean chainInvoked) {
    }
}
