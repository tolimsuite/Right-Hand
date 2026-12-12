package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.web.RequestContext;
import cn.tolim.righthand.communal.web.RequestContextHolder;
import cn.tolim.righthand.ops.SlidingWindowRateLimiter;
import cn.tolim.righthand.request.config.InMemoryRateLimiter;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.security.Principal;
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
            new InMemoryRateLimiter(new SlidingWindowRateLimiter(LIMIT, Duration.ofMinutes(1), CLOCK)),
            new ObjectMapper());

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
    void rejectsTheThirdCanvasWriteWithinTheWindow() throws Exception {
        assertTrue(dispatch(canvasWrite()).chainInvoked());
        assertTrue(dispatch(canvasWrite()).chainInvoked());

        assertFalse(dispatch(canvasWrite()).chainInvoked());
        assertFalse(dispatch(request("DELETE", "/apis/right-hand.tolim.cn/v1/canvases/c-1")).chainInvoked());
    }

    @Test
    void limitsUploadsAndMediaTasks() throws Exception {
        assertTrue(dispatch(upload()).chainInvoked());
        assertTrue(dispatch(upload()).chainInvoked());
        assertFalse(dispatch(upload()).chainInvoked());

        assertTrue(dispatch(mediaTask()).chainInvoked());
        assertTrue(dispatch(mediaTask()).chainInvoked());
        assertFalse(dispatch(mediaTask()).chainInvoked());
    }

    @Test
    void limitsManagementWrites() throws Exception {
        assertTrue(dispatch(userCreation()).chainInvoked());
        assertTrue(dispatch(userCreation()).chainInvoked());
        assertFalse(dispatch(userCreation()).chainInvoked());

        assertTrue(dispatch(channelWrite()).chainInvoked());
        assertTrue(dispatch(channelWrite()).chainInvoked());
        assertFalse(dispatch(channelWrite()).chainInvoked());

        assertTrue(dispatch(pluginWrite()).chainInvoked());
        assertTrue(dispatch(pluginWrite()).chainInvoked());
        assertFalse(dispatch(pluginWrite()).chainInvoked());
    }

    @Test
    void keepsBucketsIndependentForTheSameClient() throws Exception {
        assertTrue(dispatch(taskCreation()).chainInvoked());
        assertTrue(dispatch(taskCreation()).chainInvoked());
        assertTrue(dispatch(canvasWrite()).chainInvoked());
        assertTrue(dispatch(canvasWrite()).chainInvoked());
        assertTrue(dispatch(upload()).chainInvoked());
        assertTrue(dispatch(upload()).chainInvoked());
    }

    @Test
    void keysTheWindowPerAuthenticatedSubject() throws Exception {
        MockHttpServletRequest alice = taskCreation();
        alice.setUserPrincipal(principal("alice"));
        MockHttpServletRequest bob = taskCreation();
        bob.setUserPrincipal(principal("bob"));

        assertTrue(dispatch(alice).chainInvoked());
        assertTrue(dispatch(alice).chainInvoked());
        assertFalse(dispatch(alice).chainInvoked());
        assertTrue(dispatch(bob).chainInvoked());
    }

    @Test
    void doesNotLimitWritesOutsideTheBucketedRoutes() throws Exception {
        assertTrue(dispatch(request("POST", "/apis/right-hand.tolim.cn/v1/shares")).chainInvoked());
        assertTrue(dispatch(request("POST", "/apis/right-hand.tolim.cn/v1/shares")).chainInvoked());
        assertTrue(dispatch(request("POST", "/apis/right-hand.tolim.cn/v1/shares")).chainInvoked());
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

    private static Principal principal(String name) {
        return () -> name;
    }

    private static MockHttpServletRequest taskCreation() {
        return request("POST", "/apis/right-hand.tolim.cn/v1/tasks");
    }

    private static MockHttpServletRequest canvasWrite() {
        return request("POST", "/apis/right-hand.tolim.cn/v1/canvases/c-1/operations");
    }

    private static MockHttpServletRequest upload() {
        return request("POST", "/apis/right-hand.tolim.cn/v1/uploads");
    }

    private static MockHttpServletRequest mediaTask() {
        return request("POST", "/apis/right-hand.tolim.cn/v1/media/tasks");
    }

    private static MockHttpServletRequest userCreation() {
        return request("POST", "/apis/right-hand.tolim.cn/v1/users");
    }

    private static MockHttpServletRequest channelWrite() {
        return request("PUT", "/apis/right-hand.tolim.cn/v1/channels/c-1");
    }

    private static MockHttpServletRequest pluginWrite() {
        return request("POST", "/apis/right-hand.tolim.cn/v1/plugins");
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
