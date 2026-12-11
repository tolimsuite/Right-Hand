package cn.tolim.righthand.communal.error;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HttpStatusTest {

    @Test
    void goneExposesStatus410() {
        assertEquals(410, HttpStatus.GONE.code());
    }

    @Test
    void payloadTooLargeExposesStatus413() {
        assertEquals(413, HttpStatus.PAYLOAD_TOO_LARGE.code());
    }
}
