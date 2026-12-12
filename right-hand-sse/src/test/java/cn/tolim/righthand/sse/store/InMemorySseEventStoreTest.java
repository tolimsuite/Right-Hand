package cn.tolim.righthand.sse.store;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.tolim.righthand.sse.event.SseEvent;
import cn.tolim.righthand.sse.event.SseEventType;
import cn.tolim.righthand.sse.event.TaskProgressData;
import cn.tolim.righthand.sse.event.TaskStatusData;

class InMemorySseEventStoreTest {

    private final InMemorySseEventStore store = new InMemorySseEventStore();

    @Test
    void appendAssignsAMonotonicSequencePerTask() {
        Id taskId = Id.generate();
        SseEvent first = appendStatus(taskId);
        SseEvent second = appendProgress(taskId);

        assertEquals(1L, first.seq());
        assertEquals(2L, second.seq());
        assertTrue(first.at().isBefore(Instant.now().plusSeconds(1)));
        assertEquals(List.of(1L, 2L), store.after(taskId, 0).stream().map(SseEvent::seq).toList());
    }

    @Test
    void afterReturnsOnlyEventsPastTheCursor() {
        Id taskId = Id.generate();
        appendStatus(taskId);
        appendProgress(taskId);
        appendStatus(taskId);

        assertEquals(List.of(2L, 3L), store.after(taskId, 1).stream().map(SseEvent::seq).toList());
        assertTrue(store.after(taskId, 3).isEmpty());
    }

    @Test
    void sequencesAreIsolatedBetweenTasks() {
        Id firstTask = Id.generate();
        Id secondTask = Id.generate();
        appendStatus(firstTask);
        appendProgress(firstTask);
        appendStatus(secondTask);

        List<SseEvent> secondTaskEvents = store.after(secondTask, 0);
        assertEquals(1, secondTaskEvents.size());
        assertEquals(1L, secondTaskEvents.get(0).seq());
        assertEquals(secondTask, secondTaskEvents.get(0).taskId());
        assertEquals(List.of(1L, 2L), store.after(firstTask, 0).stream().map(SseEvent::seq).toList());
    }

    @Test
    void afterReturnsAnEmptyListForAnUnknownTask() {
        assertTrue(store.after(Id.generate(), 0).isEmpty());
    }

    @Test
    void appendKeepsTheDataInstance() {
        Id taskId = Id.generate();
        TaskStatusData data = new TaskStatusData(taskId, TaskStatus.RUNNING, Instant.now());

        SseEvent event = store.append(taskId, SseEventType.TASK_STATUS, data);

        assertSame(data, event.data());
    }

    @Test
    void appendRejectsAMissingTaskId() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> store.append(null, SseEventType.TASK_STATUS, new TaskProgressData(Id.generate(), 0, "x")))
                .errorCode());
    }

    @Test
    void afterRejectsANegativeCursor() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> store.after(Id.generate(), -1)).errorCode());
    }

    @Test
    void retainsOnlyTheNewestEventsPerTask() {
        Id taskId = Id.generate();
        for (int index = 0; index < SseEventStore.RETAINED_EVENTS_PER_TASK + 5; index++) {
            appendProgress(taskId);
        }

        List<SseEvent> retained = store.after(taskId, 0);

        assertEquals(SseEventStore.RETAINED_EVENTS_PER_TASK, retained.size());
        assertEquals(6L, retained.get(0).seq());
        assertEquals(SseEventStore.RETAINED_EVENTS_PER_TASK + 5L, retained.get(retained.size() - 1).seq());
        assertEquals(List.of(SseEventStore.RETAINED_EVENTS_PER_TASK + 5L),
                store.after(taskId, SseEventStore.RETAINED_EVENTS_PER_TASK + 4L)
                        .stream().map(SseEvent::seq).toList());
    }

    @Test
    void earliestSeqIsZeroWithoutRetainedEvents() {
        assertEquals(0L, store.earliestSeq(Id.generate()));
    }

    @Test
    void earliestSeqReportsTheOldestRetainedSequence() {
        Id taskId = Id.generate();
        appendStatus(taskId);
        appendProgress(taskId);
        assertEquals(1L, store.earliestSeq(taskId));

        for (int index = 0; index < SseEventStore.RETAINED_EVENTS_PER_TASK + 3; index++) {
            appendProgress(taskId);
        }

        assertEquals(6L, store.earliestSeq(taskId));
        assertEquals(0L, store.earliestSeq(Id.generate()));
    }

    @Test
    void earliestSeqRejectsAMissingTaskId() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> store.earliestSeq(null)).errorCode());
    }

    private SseEvent appendStatus(Id taskId) {
        return store.append(taskId, SseEventType.TASK_STATUS,
                new TaskStatusData(taskId, TaskStatus.RUNNING, Instant.now()));
    }

    private SseEvent appendProgress(Id taskId) {
        return store.append(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, 50, "half"));
    }
}
