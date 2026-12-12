package cn.tolim.righthand.sse.stream;

import org.springframework.http.HttpHeaders;

public final class SseHeaders {

    public static final String CONTENT_TYPE_EVENT_STREAM = "text/event-stream; charset=utf-8";
    public static final String CACHE_CONTROL_NO_CACHE = "no-cache, no-transform";
    public static final String CONNECTION_KEEP_ALIVE = "keep-alive";
    public static final String X_ACCEL_BUFFERING_HEADER = "X-Accel-Buffering";
    public static final String X_ACCEL_BUFFERING_OFF = "no";

    // Ported from open-ai-canvas (MIT), backend/internal/handler/routes.go (streamTaskTextEvents).
    public static HttpHeaders streamHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.CONTENT_TYPE, CONTENT_TYPE_EVENT_STREAM);
        headers.set(HttpHeaders.CACHE_CONTROL, CACHE_CONTROL_NO_CACHE);
        headers.set(HttpHeaders.CONNECTION, CONNECTION_KEEP_ALIVE);
        headers.set(X_ACCEL_BUFFERING_HEADER, X_ACCEL_BUFFERING_OFF);
        return headers;
    }

    private SseHeaders() {
    }
}
