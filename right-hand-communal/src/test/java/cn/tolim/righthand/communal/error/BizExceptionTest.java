package cn.tolim.righthand.communal.error;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class BizExceptionTest {

    @Test
    void carriesErrorCodeAndFormattedMessage() {
        BizException exception = new BizException(CommunalErrorCode.CURRENCY_MISMATCH, "CNY", "USD");
        assertEquals(CommunalErrorCode.CURRENCY_MISMATCH, exception.errorCode());
        assertEquals("COMMUNAL_1004", exception.code());
        assertEquals(HttpStatus.BAD_REQUEST, exception.httpStatus());
        assertEquals("金额币种不一致：CNY 与 USD", exception.getMessage());
        assertEquals(List.of("CNY", "USD"), exception.arguments());
    }

    @Test
    void keepsCause() {
        IllegalStateException cause = new IllegalStateException("boom");
        BizException exception = new BizException(CommunalErrorCode.INVALID_ARGUMENT, cause, "amount");
        assertSame(cause, exception.getCause());
    }

    @Test
    void resolverResolvesPerLocale() {
        assertEquals("参数不合法",
                ErrorMessageResolver.DEFAULT.resolve(Locale.SIMPLIFIED_CHINESE, CommunalErrorCode.INVALID_ARGUMENT));
        assertEquals("Invalid argument",
                ErrorMessageResolver.DEFAULT.resolve(Locale.ENGLISH, CommunalErrorCode.INVALID_ARGUMENT));
        assertEquals("参数不合法", ErrorMessageResolver.formatDefault(CommunalErrorCode.INVALID_ARGUMENT));
    }
}
