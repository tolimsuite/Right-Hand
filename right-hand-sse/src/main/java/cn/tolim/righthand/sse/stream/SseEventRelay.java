package cn.tolim.righthand.sse.stream;

import cn.tolim.righthand.sse.event.SseEvent;

public interface SseEventRelay {

    SseEventRelay NONE = event -> {
    };

    void publish(SseEvent event);
}
