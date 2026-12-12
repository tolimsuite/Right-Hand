package cn.tolim.righthand.sse.stream;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.tolim.righthand.sse.event.SseEvent;
import cn.tolim.righthand.sse.event.SseEventType;
import cn.tolim.righthand.sse.event.TaskProgressData;
import cn.tolim.righthand.sse.store.InMemorySseEventStore;

class SseReplayTest {

    private final InMemorySseEventStore store = new InMemorySseEventStore();
    private final SseReplay replay = new SseReplay(store);

    @Test
    void withoutLastEventIdReplaysEveryEvent() {
        Id taskId = Id.generate();
        append(taskId);
        append(taskId);

        assertEquals(List.of(1L, 2L),
                replay.replay(taskId, Optional.empty()).stream().map(SseEvent::seq).toList());
    }

    @Test
    void withLastEventIdReplaysOnlyNewerEvents() {
        Id taskId = Id.generate();
        append(taskId);
        append(taskId);
        append(taskId);

        assertEquals(List.of(3L),
                replay.replay(taskId, Optional.of(2L)).stream().map(SseEvent::seq).toList());
    }

    @Test
    void emptyReplayForAnUnknownTask() {
        assertTrue(replay.replay(Id.generate(), Optional.empty()).isEmpty());
    }

    @Test
    void rejectsANegativeLastEventId() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> replay.replay(Id.generate(), Optional.of(-1L))).errorCode());
    }

    @Test
    void resolvesTheCursorFromTheQueryAndHeaderStrings() {
        Id taskId = Id.generate();
        append(taskId);
        append(taskId);
        append(taskId);

        assertEquals(List.of(2L, 3L),
                replay.replay(taskId, "1", null).stream().map(SseEvent::seq).toList());
        assertEquals(List.of(3L),
                replay.replay(taskId, "1", "2").stream().map(SseEvent::seq).toList());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> replay.replay(taskId, "1", "not-a-number")).errorCode());
    }

    @Test
    void earliestSeqReportsTheOldestRetainedSequence() {
        Id taskId = Id.generate();
        assertEquals(0L, replay.earliestSeq(taskId));

        append(taskId);
        append(taskId);

        assertEquals(1L, replay.earliestSeq(taskId));
    }

    private void append(Id taskId) {
        store.append(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, 10, "step"));
    }
}
