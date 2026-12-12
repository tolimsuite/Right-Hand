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
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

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
    private static final Pattern EVENT_ID = Pattern.compile("^id: (\\d+)\\n");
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
    void appendAndBroadcastStoresAndPushesTheEvent() throws Exception {
        Id taskId = Id.generate();
        CapturingEmitter emitter = new CapturingEmitter();
        registry.register(taskId, emitter);

        SseEvent event = broadcast.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 25, "step"));

        assertEquals(1, event.seq());
        assertEquals(List.of(event), store.after(taskId, 0));
        assertTrue(emitter.awaitFrames(1, Duration.ofSeconds(2)));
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
    void appendAndBroadcastPublishesTheEventToTheConfiguredRelay() throws Exception {
        List<SseEvent> published = new CopyOnWriteArrayList<>();
        SseBroadcastService relayed = new SseBroadcastService(store, registry, published::add);
        Id taskId = Id.generate();
        CapturingEmitter emitter = new CapturingEmitter();
        registry.register(taskId, emitter);

        SseEvent event = relayed.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 25, "step"));

        assertEquals(List.of(event), published);
        assertTrue(emitter.awaitFrames(1, Duration.ofSeconds(2)));
    }

    @Test
    void attachingARelayAfterConstructionPublishesAndKeepsLocalFanout() throws Exception {
        SseBroadcastService relayed = new SseBroadcastService(store, registry);
        List<SseEvent> published = new CopyOnWriteArrayList<>();
        relayed.attachRelay(published::add);
        Id taskId = Id.generate();
        CapturingEmitter emitter = new CapturingEmitter();
        registry.register(taskId, emitter);

        SseEvent event = relayed.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 25, "step"));

        assertEquals(List.of(event), published);
        assertTrue(emitter.awaitFrames(1, Duration.ofSeconds(2)));
    }

    @Test
    void attachingASecondRelayIsRejected() {
        SseBroadcastService relayed = new SseBroadcastService(store, registry);
        relayed.attachRelay(event -> {
        });

        BizException exception = assertThrows(BizException.class, () -> relayed.attachRelay(event -> {
        }));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(List.of("relay"), exception.arguments());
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
    void streamDeliversLiveEventsAppendedDuringReplayExactlyOnce() throws Exception {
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

        assertTrue(emitter.awaitFrames(3, Duration.ofSeconds(2)));
        assertEquals(3, emitter.frames.size());
        assertTrue(emitter.frames.get(1).startsWith("id: 2\n"), emitter.frames.toString());
        assertTrue(emitter.frames.get(2).startsWith("id: 3\n"), emitter.frames.toString());
    }

    @Test
    void streamBuffersATerminalEventUntilTheReplayHandoff() throws Exception {
        ReplayHookStore hookedStore = new ReplayHookStore();
        SseEmitterRegistry hookedRegistry = new SseEmitterRegistry(MAPPER, Duration.ofHours(1));
        SseBroadcastService hookedBroadcast = new SseBroadcastService(hookedStore, hookedRegistry);
        Id taskId = Id.generate();
        hookedBroadcast.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, 10, "a"));
        hookedStore.afterRead = () -> hookedBroadcast.appendAndBroadcast(taskId, SseEventType.TASK_STATUS,
                new TaskStatusData(taskId, TaskStatus.SUCCEEDED, AT));
        CapturingEmitter emitter = new CapturingEmitter();

        hookedBroadcast.stream(taskId, emitter, 0, new TaskSnapshotData(taskId, TaskStatus.RUNNING, 10.0, AT));

        assertTrue(emitter.awaitCompleted(Duration.ofSeconds(2)));
        assertEquals(3, emitter.frames.size());
        assertTrue(emitter.frames.get(2).startsWith("id: 2\nevent: task.status\n"), emitter.frames.toString());
    }

    @Test
    void streamCompletesWhenTheSnapshotIsTerminal() throws Exception {
        Id taskId = Id.generate();
        CapturingEmitter emitter = new CapturingEmitter();

        broadcast.stream(taskId, emitter, 0, new TaskSnapshotData(taskId, TaskStatus.SUCCEEDED, 100.0, AT));

        assertTrue(emitter.awaitCompleted(Duration.ofSeconds(2)));
        broadcast.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, 50, "late"));
        assertFalse(emitter.awaitFrames(2, Duration.ofMillis(300)));
        assertEquals(1, emitter.frames.size());
    }

    @Test
    void streamCompletesWhenTheSnapshotIsCancelled() {
        Id taskId = Id.generate();
        CapturingEmitter emitter = new CapturingEmitter();

        broadcast.stream(taskId, emitter, 0, new TaskSnapshotData(taskId, TaskStatus.CANCELLED, 40.0, AT));

        assertTrue(emitter.isCompleted());
        assertEquals(1, emitter.frames.size());
    }

    @Test
    void streamCompletesAfterReplayingATerminalStatusEvent() {
        Id taskId = Id.generate();
        broadcast.appendAndBroadcast(taskId, SseEventType.TASK_STATUS,
                new TaskStatusData(taskId, TaskStatus.FAILED, AT));
        CapturingEmitter emitter = new CapturingEmitter();

        broadcast.stream(taskId, emitter, 0, new TaskSnapshotData(taskId, TaskStatus.RUNNING, 10.0, AT));

        assertTrue(emitter.isCompleted());
        assertEquals(2, emitter.frames.size());
    }

    @Test
    void streamCompletesAfterReplayingACancelledStatusEvent() {
        Id taskId = Id.generate();
        broadcast.appendAndBroadcast(taskId, SseEventType.TASK_STATUS,
                new TaskStatusData(taskId, TaskStatus.CANCELLED, AT));
        CapturingEmitter emitter = new CapturingEmitter();

        broadcast.stream(taskId, emitter, 0, new TaskSnapshotData(taskId, TaskStatus.RUNNING, 10.0, AT));

        assertTrue(emitter.isCompleted());
        assertEquals(2, emitter.frames.size());
    }

    @Test
    void concurrentPublishersDeliverTheLogInSequenceOrder() throws Exception {
        Id taskId = Id.generate();
        CapturingEmitter emitter = new CapturingEmitter();
        registry.register(taskId, emitter);
        int publishers = 4;
        int eventsPerPublisher = 25;
        ExecutorService pool = Executors.newFixedThreadPool(publishers);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<?>> tasks = new ArrayList<>();
            for (int publisher = 0; publisher < publishers; publisher++) {
                tasks.add(pool.submit(() -> {
                    start.await();
                    for (int index = 0; index < eventsPerPublisher; index++) {
                        broadcast.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS,
                                new TaskProgressData(taskId, 10, "step"));
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> task : tasks) {
                task.get(5, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertTrue(emitter.awaitFrames(publishers * eventsPerPublisher, Duration.ofSeconds(5)));
        assertEquals(IntStream.rangeClosed(1, publishers * eventsPerPublisher).asLongStream().boxed().toList(),
                eventIds(emitter.frames));
    }

    @Test
    void subscribersReplayingDuringPublishingReceiveAContiguousStream() throws Exception {
        Id taskId = Id.generate();
        for (int index = 0; index < 60; index++) {
            appendProgress(taskId, index);
        }
        int lastSeq = 101;
        List<Long> cursors = List.of(0L, 25L, 60L);
        List<Subscriber> subscribers = new CopyOnWriteArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(cursors.size() + 1);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<?>> tasks = new ArrayList<>();
            tasks.add(pool.submit(() -> {
                start.await();
                for (int index = 60; index < 100; index++) {
                    appendProgress(taskId, index);
                }
                broadcast.appendAndBroadcast(taskId, SseEventType.TASK_STATUS,
                        new TaskStatusData(taskId, TaskStatus.SUCCEEDED, AT));
                return null;
            }));
            for (long cursor : cursors) {
                Subscriber subscriber = new Subscriber(cursor, new CapturingEmitter());
                subscribers.add(subscriber);
                tasks.add(pool.submit(() -> {
                    start.await();
                    broadcast.stream(taskId, subscriber.emitter(), cursor,
                            new TaskSnapshotData(taskId, TaskStatus.RUNNING, 10.0, AT));
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> task : tasks) {
                task.get(5, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertEquals(cursors.size(), subscribers.size());
        for (Subscriber subscriber : subscribers) {
            long cursor = subscriber.cursor();
            CapturingEmitter emitter = subscriber.emitter();
            assertTrue(emitter.awaitCompleted(Duration.ofSeconds(5)), "subscriber " + cursor);
            List<String> frames = emitter.frames;
            assertTrue(frames.get(0).startsWith("event: task.snapshot\n"), frames.toString());
            assertTrue(frames.get(frames.size() - 1).startsWith("id: " + lastSeq + "\nevent: task.status\n"),
                    frames.toString());
            assertEquals(IntStream.rangeClosed((int) cursor + 1, lastSeq).asLongStream().boxed().toList(),
                    eventIds(frames.subList(1, frames.size())), "subscriber " + cursor);
        }
    }

    private record Subscriber(long cursor, CapturingEmitter emitter) {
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

    private static List<Long> eventIds(List<String> frames) {
        return frames.stream().map(EVENT_ID::matcher).filter(Matcher::find)
                .map(matcher -> Long.parseLong(matcher.group(1))).toList();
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
        private final CountDownLatch completed = new CountDownLatch(1);
        private final Object monitor = new Object();

        @Override
        public void send(Set<DataWithMediaType> items) {
            synchronized (monitor) {
                for (DataWithMediaType item : items) {
                    frames.add(String.valueOf(item.getData()));
                }
                monitor.notifyAll();
            }
        }

        @Override
        public void complete() {
            completed.countDown();
        }

        boolean isCompleted() {
            return completed.getCount() == 0;
        }

        boolean awaitCompleted(Duration timeout) throws InterruptedException {
            return completed.await(timeout.toMillis(), TimeUnit.MILLISECONDS);
        }

        boolean awaitFrames(int count, Duration timeout) throws InterruptedException {
            long deadline = System.nanoTime() + timeout.toNanos();
            synchronized (monitor) {
                while (frames.size() < count) {
                    long remaining = deadline - System.nanoTime();
                    if (remaining <= 0) {
                        return false;
                    }
                    TimeUnit.NANOSECONDS.timedWait(monitor, remaining);
                }
                return true;
            }
        }
    }
}
