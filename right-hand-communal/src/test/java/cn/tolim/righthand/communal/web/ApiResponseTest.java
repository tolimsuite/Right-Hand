package cn.tolim.righthand.communal.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ApiResponseTest {

    @AfterEach
    void clearContext() {
        RequestContextHolder.clear();
    }

    @Test
    void successAndFailureShareTheSameShell() {
        RequestContextHolder.open(new RequestContext("trace-1", "user-1", null, null));
        ApiResponse<String> success = ApiResponse.success("payload");
        assertEquals(ApiResponse.SUCCESS_CODE, success.code());
        assertEquals(ApiResponse.SUCCESS_MESSAGE, success.message());
        assertEquals("payload", success.data());
        assertEquals("trace-1", success.traceId());

        ApiResponse<String> failure = ApiResponse.failure(CommunalErrorCode.INVALID_ARGUMENT);
        assertEquals("COMMUNAL_1000", failure.code());
        assertEquals("参数不合法", failure.message());
        assertNull(failure.data());
        assertEquals("trace-1", failure.traceId());
    }

    @Test
    void worksWithoutRequestContext() {
        ApiResponse<Void> response = ApiResponse.success();
        assertNull(response.traceId());
        assertNull(response.data());
    }

    @Test
    void resolvesFailureMessagesPerLocale() {
        assertEquals("Invalid argument",
                ApiResponse.failure(Locale.ENGLISH, CommunalErrorCode.INVALID_ARGUMENT).message());
        assertEquals("参数不合法",
                ApiResponse.failure(Locale.SIMPLIFIED_CHINESE, CommunalErrorCode.INVALID_ARGUMENT).message());
    }

    @Test
    void mapsBizExceptionWithArgumentsPerLocale() {
        BizException exception = new BizException(CommunalErrorCode.CURRENCY_MISMATCH, "CNY", "USD");
        ApiResponse<Void> response = ApiResponse.failure(Locale.ENGLISH, exception);
        assertEquals("COMMUNAL_1004", response.code());
        assertEquals("Currency mismatch: CNY and USD", response.message());
        assertNull(response.data());
    }
}
