package cn.tolim.righthand.sse.event;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;

public record SseEvent(long seq, Id taskId, SseEventType type, Object data, Instant at) {

    public SseEvent {
        Validate.range(seq, "seq", 1, Long.MAX_VALUE);
        Validate.notNull(taskId, "taskId");
        Validate.notNull(type, "type");
        Validate.notNull(data, "data");
        Validate.notNull(at, "at");
    }
}
