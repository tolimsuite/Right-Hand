package cn.tolim.righthand.communal.error;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HttpStatusTest {

    @Test
    void goneExposesStatus410() {
        assertEquals(410, HttpStatus.GONE.code());
    }
}
