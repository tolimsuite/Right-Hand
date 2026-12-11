package cn.tolim.righthand.sse;

import cn.tolim.righthand.communal.id.Id;

import java.util.List;

public interface SseEventStore {

    SseEvent append(Id taskId, SseEventType type, Object data);

    List<SseEvent> after(Id taskId, long lastSeq);

    long earliestSeq(Id taskId);
}
