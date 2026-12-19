package cn.tolim.righthand.support.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import cn.tolim.righthand.support.result.ApiErrorDetails;
import java.io.IOException;
import org.junit.jupiter.api.Test;

class ServiceExceptionTest {

    @Test
    void serviceExceptionKeepsStructuredFields() {
        ServiceException exception = new ServiceException("failed", 500);
        ApiErrorDetails details = new ApiErrorDetails();
        details.setErrorCode("bad_request");

        assertSame(exception, exception.setDetailMessage("internal detail"));
        assertSame(exception, exception.setTaskErrorJson("{\"safe\":true}"));
        assertSame(exception, exception.setClientErrorData(details));
        assertSame(exception, exception.setMessage("changed"));

        assertEquals("changed", exception.getMessage());
        assertEquals(500, exception.getCode());
        assertEquals("internal detail", exception.getDetailMessage());
        assertEquals("{\"safe\":true}", exception.getTaskErrorJson());
        assertSame(details, exception.getClientErrorData());
        assertEquals("failed", new ServiceException("failed").getMessage());
    }

    @Test
    void utilityAndCryptoExceptionsPreserveCause() {
        IOException cause = new IOException("disk");
        UtilException util = new UtilException("wrap", cause);
        assertEquals("wrap", util.getMessage());
        assertSame(cause, util.getCause());
        assertInstanceOf(RuntimeException.class, new UtilException("plain"));

        ApiCryptoException crypto = new ApiCryptoException("bad envelope", cause);
        assertEquals("bad envelope", crypto.getMessage());
        assertSame(cause, crypto.getCause());
    }
}
