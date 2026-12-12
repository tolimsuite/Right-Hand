package cn.tolim.righthand.sse;

import cn.tolim.righthand.communal.id.Id;

import java.util.List;

public interface SseEventStore {

    // Ported from open-ai-canvas (MIT): token deltas share the replay window with lifecycle events.
    int RETAINED_EVENTS_PER_TASK = 512;

    SseEvent append(Id taskId, SseEventType type, Object data);

    List<SseEvent> after(Id taskId, long lastSeq);

    long earliestSeq(Id taskId);
}
