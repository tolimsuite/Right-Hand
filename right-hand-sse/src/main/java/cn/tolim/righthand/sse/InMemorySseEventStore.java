package cn.tolim.righthand.sse;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicLong;

public final class InMemorySseEventStore implements SseEventStore {

    // Ported from open-ai-canvas (MIT), backend/internal/repository/cloud_agent.go (CloudAgentJournalWindow).
    // Token deltas share the replay window with lifecycle events.
    static final int RETAINED_EVENTS_PER_TASK = 512;

    private final ConcurrentHashMap<Id, TaskEvents> tasks = new ConcurrentHashMap<>();

    @Override
    public SseEvent append(Id taskId, SseEventType type, Object data) {
        Validate.notNull(taskId, "taskId");
        TaskEvents events = tasks.computeIfAbsent(taskId, ignored -> new TaskEvents());
        long seq = events.sequence.incrementAndGet();
        SseEvent event = new SseEvent(seq, taskId, type, data, Instant.now());
        events.bySeq.put(seq, event);
        while (events.bySeq.size() > RETAINED_EVENTS_PER_TASK) {
            events.bySeq.pollFirstEntry();
        }
        return event;
    }

    @Override
    public List<SseEvent> after(Id taskId, long lastSeq) {
        Validate.notNull(taskId, "taskId");
        Validate.range(lastSeq, "lastSeq", 0, Long.MAX_VALUE);
        TaskEvents events = tasks.get(taskId);
        return events == null ? List.of() : List.copyOf(events.bySeq.tailMap(lastSeq, false).values());
    }

    @Override
    public long earliestSeq(Id taskId) {
        Validate.notNull(taskId, "taskId");
        TaskEvents events = tasks.get(taskId);
        if (events == null) {
            return 0L;
        }
        Map.Entry<Long, SseEvent> earliest = events.bySeq.firstEntry();
        return earliest == null ? 0L : earliest.getKey();
    }

    private static final class TaskEvents {

        private final AtomicLong sequence = new AtomicLong();
        private final ConcurrentSkipListMap<Long, SseEvent> bySeq = new ConcurrentSkipListMap<>();
    }
}
