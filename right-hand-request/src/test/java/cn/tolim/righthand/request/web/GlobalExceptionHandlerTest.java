package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.web.ApiResponse;
import cn.tolim.righthand.communal.web.RequestContext;
import cn.tolim.righthand.communal.web.RequestContextHolder;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void mapsBizExceptionToItsHttpStatusAndEnvelope() {
        ResponseEntity<ApiResponse<Void>> response = handler.handleBizException(
                new BizException(CommunalErrorCode.NOT_FOUND, "abc"),
                new MockHttpServletRequest("GET", "/apis/right-hand.tolim.cn/v1/tasks/abc"), Locale.ENGLISH);

        assertEquals(404, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertEquals("COMMUNAL_1008", response.getBody().code());
        assertNotNull(response.getBody().message());
        assertNull(response.getBody().data());
    }

    @Test
    void includesTheTraceIdOfTheOpenRequestContext() {
        RequestContextHolder.open(RequestContext.of("trace-123"));
        try {
            ResponseEntity<ApiResponse<Void>> response = handler.handleBizException(
                    new BizException(CommunalErrorCode.INVALID_ARGUMENT, "canvasId"),
                    new MockHttpServletRequest("POST", "/apis/right-hand.tolim.cn/v1/tasks"), Locale.ENGLISH);

            assertEquals("trace-123", response.getBody().traceId());
        } finally {
            RequestContextHolder.clear();
        }
    }

    @Test
    void mapsUnreadableRequestsToInvalidArgument() {
        ResponseEntity<ApiResponse<Void>> response = handler.handleInvalidRequest(
                new HttpMessageNotReadableException("bad body", new MockHttpInputMessage(new byte[0])),
                new MockHttpServletRequest("POST", "/apis/right-hand.tolim.cn/v1/tasks"), Locale.ENGLISH);

        assertEquals(400, response.getStatusCode().value());
        assertEquals("COMMUNAL_1000", response.getBody().code());
    }

    @Test
    void mapsRangeNotSatisfiableToItsOwnEnvelope() {
        ResponseEntity<ApiResponse<Void>> response = handler.handleRangeNotSatisfiable(
                new RangeNotSatisfiableException(),
                new MockHttpServletRequest("GET", "/apis/right-hand.tolim.cn/v1/assets/abc/content"));

        assertEquals(416, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertEquals("RANGE_NOT_SATISFIABLE", response.getBody().code());
        assertNotNull(response.getBody().message());
        assertNull(response.getBody().data());
    }

    @Test
    void mapsUnexpectedExceptionsToAFixedServerError() {
        ResponseEntity<ApiResponse<Void>> response = handler.handleUnexpectedException(
                new IllegalStateException("SQL select * from tasks at cn.tolim.Secret"),
                new MockHttpServletRequest("GET", "/apis/right-hand.tolim.cn/v1/tasks"));

        assertEquals(500, response.getStatusCode().value());
        assertEquals("COMMUNAL_1011", response.getBody().code());
        assertNotNull(response.getBody().message());
        assertFalse(response.getBody().message().contains("SQL"));
        assertFalse(response.getBody().message().contains("IllegalStateException"));
        assertFalse(response.getBody().message().contains("cn.tolim.Secret"));
    }
}
