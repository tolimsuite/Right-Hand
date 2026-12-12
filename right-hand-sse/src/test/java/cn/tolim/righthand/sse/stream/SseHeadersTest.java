package cn.tolim.righthand.sse.stream;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SseHeadersTest {

    @Test
    void declaresTheDisabledBufferingStreamHeaders() {
        HttpHeaders headers = SseHeaders.streamHeaders();

        assertEquals("text/event-stream; charset=utf-8", headers.getFirst(HttpHeaders.CONTENT_TYPE));
        assertEquals("no-cache, no-transform", headers.getFirst(HttpHeaders.CACHE_CONTROL));
        assertEquals("keep-alive", headers.getFirst(HttpHeaders.CONNECTION));
        assertEquals("no", headers.getFirst(SseHeaders.X_ACCEL_BUFFERING_HEADER));
    }
}
