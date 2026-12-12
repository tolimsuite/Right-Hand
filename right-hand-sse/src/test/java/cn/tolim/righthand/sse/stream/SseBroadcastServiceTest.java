package cn.tolim.righthand.sse.stream;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter.DataWithMediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.tolim.righthand.sse.event.SseEvent;
import cn.tolim.righthand.sse.event.SseEventType;
import cn.tolim.righthand.sse.event.TaskProgressData;
import cn.tolim.righthand.sse.event.TaskSnapshotData;
import cn.tolim.righthand.sse.event.TaskStatusData;
import cn.tolim.righthand.sse.store.SseEventStore;
import cn.tolim.righthand.sse.store.InMemorySseEventStore;

class SseBroadcastServiceTest {

    private static final Instant AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new SimpleModule("test-instant")
            .addSerializer(Instant.class, new JsonSerializer<>() {
                @Override
                public void serialize(Instant value, JsonGenerator generator, SerializerProvider serializers)
                        throws IOException {
                    generator.writeString(DateTimeFormatter.ISO_INSTANT.format(value));
                }
            }));

    private final InMemorySseEventStore store = new InMemorySseEventStore();
    private final SseEmitterRegistry registry = new SseEmitterRegistry(MAPPER, Duration.ofHours(1));
    private final SseBroadcastService broadcast = new SseBroadcastService(store, registry);

    @Test
    void appendAndBroadcastStoresAndPushesTheEvent() {
        Id taskId = Id.generate();
        CapturingEmitter emitter = new CapturingEmitter();
        registry.register(taskId, emitter);

        SseEvent event = broadcast.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 25, "step"));

        assertEquals(1, event.seq());
        assertEquals(List.of(event), store.after(taskId, 0));
        assertEquals(List.of("id: 1\nevent: task.progress\ndata: {\"taskId\":\"" + taskId.value()
                + "\",\"percent\":25.0,\"message\":\"step\"}\n\n"), emitter.frames);
    }

    @Test
    void replayReturnsOnlyNewerEvents() {
        Id taskId = Id.generate();
        broadcast.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, 10, "a"));
        broadcast.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, 20, "b"));

        List<Long> replayed = broadcast.replay(taskId, 1).stream().map(SseEvent::seq).toList();

        assertEquals(List.of(2L), replayed);
    }

    @Test
    void replayWithoutCursorReturnsEveryEvent() {
        Id taskId = Id.generate();
        broadcast.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, 10, "a"));

        assertEquals(1, broadcast.replay(taskId, 0).size());
    }

    @Test
    void earliestSeqReportsTheRetentionWindowOfTheStore() {
        Id taskId = Id.generate();
        assertEquals(0L, broadcast.earliestSeq(taskId));

        broadcast.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, 10, "a"));

        assertEquals(1L, broadcast.earliestSeq(taskId));
        assertEquals(0L, broadcast.earliestSeq(Id.generate()));
    }

    @Test
    void replayRejectsANegativeCursor() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> broadcast.replay(Id.generate(), -1)).errorCode());
    }

    @Test
    void replayResolvesTheCursorFromTheQueryAndTheLastEventIdHeader() {
        Id taskId = Id.generate();
        appendProgress(taskId, 10);
        appendProgress(taskId, 20);
        appendProgress(taskId, 30);

        assertEquals(List.of(3L), broadcast.replay(taskId, "1", "2").stream().map(SseEvent::seq).toList());
        assertEquals(List.of(1L, 2L, 3L),
                broadcast.replay(taskId, null, null).stream().map(SseEvent::seq).toList());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> broadcast.replay(taskId, null, "not-a-number")).errorCode());
    }

    @Test
    void appendAndBroadcastWithoutListenersStillStoresTheEvent() {
        Id taskId = Id.generate();

        SseEvent event = broadcast.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 10, "a"));

        assertTrue(store.after(taskId, event.seq() - 1).contains(event));
    }

    @Test
    void streamStartsWithTheSnapshotThenReplaysStoredEvents() {
        Id taskId = Id.generate();
        appendProgress(taskId, 10);
        appendProgress(taskId, 20);
        CapturingEmitter emitter = new CapturingEmitter();

        broadcast.stream(taskId, emitter, 0, new TaskSnapshotData(taskId, TaskStatus.RUNNING, 10.0, AT));

        assertEquals(3, emitter.frames.size());
        assertTrue(emitter.frames.get(0).startsWith("event: task.snapshot\ndata: {"), emitter.frames.toString());
        assertFalse(emitter.frames.get(0).contains("id: "), emitter.frames.get(0));
        assertTrue(emitter.frames.get(1).startsWith("id: 1\nevent: task.progress\ndata: "), emitter.frames.toString());
        assertTrue(emitter.frames.get(2).startsWith("id: 2\nevent: task.progress\ndata: "), emitter.frames.toString());
    }

    @Test
    void streamResumesExactlyAfterTheLastEventId() {
        Id taskId = Id.generate();
        appendProgress(taskId, 10);
        appendProgress(taskId, 20);
        appendProgress(taskId, 30);
        CapturingEmitter emitter = new CapturingEmitter();

        broadcast.stream(taskId, emitter, 1, new TaskSnapshotData(taskId, TaskStatus.RUNNING, 10.0, AT));

        assertEquals(3, emitter.frames.size());
        assertFalse(emitter.frames.stream().anyMatch(frame -> frame.startsWith("id: 1\n")), emitter.frames.toString());
        assertTrue(emitter.frames.get(1).startsWith("id: 2\n"), emitter.frames.toString());
        assertTrue(emitter.frames.get(2).startsWith("id: 3\n"), emitter.frames.toString());
    }

    @Test
    void streamTreatsAFutureCursorAsAnEmptyReplay() {
        Id taskId = Id.generate();
        appendProgress(taskId, 10);
        CapturingEmitter emitter = new CapturingEmitter();

        broadcast.stream(taskId, emitter, 99, new TaskSnapshotData(taskId, TaskStatus.RUNNING, 10.0, AT));

        assertEquals(1, emitter.frames.size());
        assertTrue(emitter.frames.get(0).startsWith("event: task.snapshot\ndata: "), emitter.frames.toString());
    }

    @Test
    void streamDeliversLiveEventsAppendedDuringReplayExactlyOnce() {
        ReplayHookStore hookedStore = new ReplayHookStore();
        SseEmitterRegistry hookedRegistry = new SseEmitterRegistry(MAPPER, Duration.ofHours(1));
        SseBroadcastService hookedBroadcast = new SseBroadcastService(hookedStore, hookedRegistry);
        Id taskId = Id.generate();
        hookedBroadcast.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, 10, "a"));
        hookedBroadcast.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, 20, "b"));
        hookedStore.afterRead = () -> hookedBroadcast.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 30, "c"));
        CapturingEmitter emitter = new CapturingEmitter();

        hookedBroadcast.stream(taskId, emitter, 1, new TaskSnapshotData(taskId, TaskStatus.RUNNING, 20.0, AT));

        assertEquals(3, emitter.frames.size());
        assertTrue(emitter.frames.get(1).startsWith("id: 2\n"), emitter.frames.toString());
        assertTrue(emitter.frames.get(2).startsWith("id: 3\n"), emitter.frames.toString());
    }

    @Test
    void streamBuffersATerminalEventUntilTheReplayHandoff() {
        ReplayHookStore hookedStore = new ReplayHookStore();
        SseEmitterRegistry hookedRegistry = new SseEmitterRegistry(MAPPER, Duration.ofHours(1));
        SseBroadcastService hookedBroadcast = new SseBroadcastService(hookedStore, hookedRegistry);
        Id taskId = Id.generate();
        hookedBroadcast.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, 10, "a"));
        hookedStore.afterRead = () -> hookedBroadcast.appendAndBroadcast(taskId, SseEventType.TASK_STATUS,
                new TaskStatusData(taskId, TaskStatus.SUCCEEDED, AT));
        CapturingEmitter emitter = new CapturingEmitter();

        hookedBroadcast.stream(taskId, emitter, 0, new TaskSnapshotData(taskId, TaskStatus.RUNNING, 10.0, AT));

        assertEquals(3, emitter.frames.size());
        assertTrue(emitter.frames.get(2).startsWith("id: 2\nevent: task.status\n"), emitter.frames.toString());
        assertTrue(emitter.completed);
    }

    @Test
    void streamCompletesWhenTheSnapshotIsTerminal() {
        Id taskId = Id.generate();
        CapturingEmitter emitter = new CapturingEmitter();

        broadcast.stream(taskId, emitter, 0, new TaskSnapshotData(taskId, TaskStatus.SUCCEEDED, 100.0, AT));

        assertTrue(emitter.completed);
        broadcast.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, 50, "late"));
        assertEquals(1, emitter.frames.size());
    }

    @Test
    void streamCompletesAfterReplayingATerminalStatusEvent() {
        Id taskId = Id.generate();
        broadcast.appendAndBroadcast(taskId, SseEventType.TASK_STATUS,
                new TaskStatusData(taskId, TaskStatus.FAILED, AT));
        CapturingEmitter emitter = new CapturingEmitter();

        broadcast.stream(taskId, emitter, 0, new TaskSnapshotData(taskId, TaskStatus.RUNNING, 10.0, AT));

        assertTrue(emitter.completed);
        assertEquals(2, emitter.frames.size());
    }

    @Test
    void streamRejectsMissingArguments() {
        Id taskId = Id.generate();
        TaskSnapshotData snapshot = new TaskSnapshotData(taskId, TaskStatus.RUNNING, 10.0, AT);

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> broadcast.stream(null, new CapturingEmitter(), 0, snapshot)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> broadcast.stream(taskId, null, 0, snapshot)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> broadcast.stream(taskId, new CapturingEmitter(), -1, snapshot)).errorCode());
    }

    private void appendProgress(Id taskId, double percent) {
        store.append(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, percent, "step"));
    }

    private static final class ReplayHookStore implements SseEventStore {

        private final InMemorySseEventStore delegate = new InMemorySseEventStore();
        private Runnable afterRead = () -> {
        };

        @Override
        public SseEvent append(Id taskId, SseEventType type, Object data) {
            return delegate.append(taskId, type, data);
        }

        @Override
        public List<SseEvent> after(Id taskId, long lastSeq) {
            List<SseEvent> replayed = delegate.after(taskId, lastSeq);
            Runnable hook = afterRead;
            afterRead = () -> {
            };
            hook.run();
            return replayed;
        }

        @Override
        public long earliestSeq(Id taskId) {
            return delegate.earliestSeq(taskId);
        }
    }

    private static final class CapturingEmitter extends SseEmitter {

        private final List<String> frames = new CopyOnWriteArrayList<>();
        private volatile boolean completed;

        @Override
        public void send(Set<DataWithMediaType> items) {
            for (DataWithMediaType item : items) {
                frames.add(String.valueOf(item.getData()));
            }
        }

        @Override
        public void complete() {
            completed = true;
        }
    }
}
