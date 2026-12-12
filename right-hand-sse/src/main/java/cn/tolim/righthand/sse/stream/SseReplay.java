package cn.tolim.righthand.sse.stream;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.List;
import java.util.Optional;
import cn.tolim.righthand.sse.event.SseEvent;
import cn.tolim.righthand.sse.store.SseEventStore;

public final class SseReplay {

    private final SseEventStore store;

    public SseReplay(SseEventStore store) {
        this.store = Validate.notNull(store, "store");
    }

    public List<SseEvent> replay(Id taskId, Optional<Long> lastEventId) {
        Validate.notNull(lastEventId, "lastEventId");
        return store.after(Validate.notNull(taskId, "taskId"), lastEventId.orElse(SseCursor.NO_CURSOR));
    }

    public List<SseEvent> replay(Id taskId, String after, String lastEventId) {
        return replay(taskId, Optional.of(SseCursor.resolve(after, lastEventId)));
    }

    public long earliestSeq(Id taskId) {
        return store.earliestSeq(Validate.notNull(taskId, "taskId"));
    }
}
