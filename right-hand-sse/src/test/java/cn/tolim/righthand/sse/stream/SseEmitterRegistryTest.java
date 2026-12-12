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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.tolim.righthand.sse.event.SseEvent;
import cn.tolim.righthand.sse.event.SseEventType;
import cn.tolim.righthand.sse.event.TaskProgressData;
import cn.tolim.righthand.sse.event.TaskSnapshotData;
import cn.tolim.righthand.sse.event.TaskStatusData;
import cn.tolim.righthand.sse.store.InMemorySseEventStore;
import cn.tolim.righthand.sse.store.SseEventStore;

class SseEmitterRegistryTest {

    private static final Duration LONG_INTERVAL = Duration.ofHours(1);

    @Test
    void fanoutWritesAReplayFrameOnlyToEmittersOfTheTask() throws Exception {
        InMemorySseEventStore store = new InMemorySseEventStore();
        SseEmitterRegistry registry = registry(LONG_INTERVAL);
        Id taskId = Id.generate();
        Id otherTaskId = Id.generate();
        RecordingEmitter emitter = new RecordingEmitter();
        RecordingEmitter other = new RecordingEmitter();
        registry.register(taskId, emitter);
        registry.register(otherTaskId, other);
        SseEvent event = store.append(taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 40, "step"));

        registry.fanout(event);

        assertTrue(emitter.awaitFrames(1, Duration.ofSeconds(2)));
        assertEquals(List.of("id: 1\nevent: task.progress\ndata: {\"taskId\":\"" + taskId.value()
                + "\",\"percent\":40.0,\"message\":\"step\"}\n\n"), emitter.frames);
        assertTrue(other.frames.isEmpty());
    }

    @Test
    void sendWithoutSequenceWritesTheSnapshotFrame() throws IOException {
        SseEmitterRegistry registry = registry(LONG_INTERVAL);
        RecordingEmitter emitter = new RecordingEmitter();
        Id taskId = Id.generate();

        registry.send(emitter, SseEventType.TASK_SNAPSHOT, new TaskSnapshotData(taskId, TaskStatus.PENDING,
                null, Instant.parse("2026-12-11T00:00:00Z")));

        assertEquals(List.of("event: task.snapshot\ndata: {\"taskId\":\"" + taskId.value()
                + "\",\"status\":\"PENDING\",\"percent\":null,\"at\":\"2026-12-11T00:00:00Z\"}\n\n"),
                emitter.frames);
    }

    @Test
    void terminalStatusCompletesTheTaskEmitters() throws Exception {
        InMemorySseEventStore store = new InMemorySseEventStore();
        SseEmitterRegistry registry = registry(LONG_INTERVAL);
        Id taskId = Id.generate();
        RecordingEmitter emitter = new RecordingEmitter();
        registry.register(taskId, emitter);
        SseEvent terminal = store.append(taskId, SseEventType.TASK_STATUS,
                new TaskStatusData(taskId, TaskStatus.SUCCEEDED, Instant.parse("2026-12-11T00:00:00Z")));

        registry.fanout(terminal);

        assertTrue(emitter.awaitCompleted(Duration.ofSeconds(2)));
        SseEvent later = store.append(taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 50, "too late"));
        registry.fanout(later);
        assertEquals(1, emitter.frames.size());
    }

    @Test
    void cancelledStatusIsTerminalAndCompletesTheTaskEmitters() throws Exception {
        InMemorySseEventStore store = new InMemorySseEventStore();
        SseEmitterRegistry registry = registry(LONG_INTERVAL);
        Id taskId = Id.generate();
        RecordingEmitter emitter = new RecordingEmitter();
        registry.register(taskId, emitter);

        registry.fanout(store.append(taskId, SseEventType.TASK_STATUS,
                new TaskStatusData(taskId, TaskStatus.CANCELLED, Instant.parse("2026-12-11T00:00:00Z"))));

        assertTrue(emitter.awaitCompleted(Duration.ofSeconds(2)));
        registry.fanout(store.append(taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 50, "too late")));
        assertEquals(List.of("id: 1\nevent: task.status\ndata: {\"taskId\":\"" + taskId.value()
                + "\",\"status\":\"CANCELLED\",\"at\":\"2026-12-11T00:00:00Z\"}\n\n"), emitter.frames);
    }

    @Test
    void unregisterStopsDelivery() throws IOException {
        InMemorySseEventStore store = new InMemorySseEventStore();
        SseEmitterRegistry registry = registry(LONG_INTERVAL);
        Id taskId = Id.generate();
        RecordingEmitter emitter = new RecordingEmitter();
        registry.register(taskId, emitter);
        registry.unregister(emitter);

        registry.fanout(store.append(taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 10, "step")));

        assertTrue(emitter.frames.isEmpty());
    }

    @Test
    void heartbeatRepeatsTheCommentFrame() throws InterruptedException {
        SseEmitterRegistry registry = registry(Duration.ofMillis(10));
        Id taskId = Id.generate();
        RecordingEmitter emitter = new RecordingEmitter();
        registry.register(taskId, emitter);

        assertTrue(emitter.awaitHeartbeat(Duration.ofSeconds(2)));

        registry.complete(taskId);
    }

    @Test
    void heartbeatFramesDoNotConsumeTheEventSequence() throws Exception {
        InMemorySseEventStore store = new InMemorySseEventStore();
        SseEmitterRegistry registry = registry(Duration.ofMillis(10));
        Id taskId = Id.generate();
        RecordingEmitter emitter = new RecordingEmitter();
        registry.register(taskId, emitter);
        assertTrue(emitter.awaitHeartbeat(Duration.ofSeconds(2)));

        registry.fanout(store.append(taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 10, "step")));

        assertTrue(emitter.awaitFrames(2, Duration.ofSeconds(2)), emitter.frames.toString());
        assertTrue(emitter.frames.contains(": heartbeat\n\n"), emitter.frames.toString());
        assertTrue(emitter.frames.contains("id: 1\nevent: task.progress\ndata: {\"taskId\":\"" + taskId.value()
                + "\",\"percent\":10.0,\"message\":\"step\"}\n\n"), emitter.frames.toString());
        registry.complete(taskId);
    }

    @Test
    void fanoutDropsEventsAlreadySentToTheEmitter() throws Exception {
        InMemorySseEventStore store = new InMemorySseEventStore();
        SseEmitterRegistry registry = registry(LONG_INTERVAL);
        Id taskId = Id.generate();
        RecordingEmitter emitter = new RecordingEmitter();
        registry.register(taskId, emitter);
        SseEvent event = store.append(taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 10, "step"));

        registry.send(emitter, event);
        registry.fanout(event);

        assertFalse(emitter.awaitFrames(2, Duration.ofMillis(300)));
        assertEquals(1, emitter.frames.size());
    }

    @Test
    void replayingSubscriptionDeliversBufferedLiveEventsAfterTheHandoffExactlyOnce() throws Exception {
        InMemorySseEventStore store = new InMemorySseEventStore();
        SseEmitterRegistry registry = registry(LONG_INTERVAL);
        Id taskId = Id.generate();
        RecordingEmitter emitter = new RecordingEmitter();
        SseEmitterRegistry.SseSubscription subscription = registry.subscribeForReplay(taskId, emitter);
        SseEvent replayed = store.append(taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 10, "first"));
        registry.send(emitter, replayed);
        SseEvent live = store.append(taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 20, "second"));
        registry.fanout(live);
        assertEquals(1, emitter.frames.size());

        registry.finishReplay(subscription);

        assertTrue(emitter.awaitFrames(2, Duration.ofSeconds(2)));
        assertEquals(2, emitter.frames.size());
        assertTrue(emitter.frames.get(1).startsWith("id: 2\nevent: task.progress\ndata: "), emitter.frames.toString());
        registry.fanout(live);
        assertFalse(emitter.awaitFrames(3, Duration.ofMillis(300)));
        assertEquals(2, emitter.frames.size());
    }

    @Test
    void aStalledConsumerNeverBlocksFanoutAndIsDisconnectedAroundTheReplayWindow() throws Exception {
        InMemorySseEventStore store = new InMemorySseEventStore();
        SseEmitterRegistry registry = registry(LONG_INTERVAL);
        Id taskId = Id.generate();
        Id otherTaskId = Id.generate();
        StallingEmitter stalled = new StallingEmitter();
        RecordingEmitter other = new RecordingEmitter();
        registry.register(taskId, stalled);
        registry.register(otherTaskId, other);
        registry.fanout(store.append(taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 10, "prime")));
        assertTrue(stalled.awaitFirstWrite(Duration.ofSeconds(2)));

        // Another task keeps streaming while the stalled write is still blocked.
        registry.fanout(store.append(otherTaskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(otherTaskId, 10, "unaffected")));
        assertTrue(other.awaitFrames(1, Duration.ofSeconds(2)));

        int burst = SseEventStore.RETAINED_EVENTS_PER_TASK + 8;
        ExecutorService publisher = Executors.newSingleThreadExecutor();
        try {
            Future<?> publishing = publisher.submit(() -> {
                for (int index = 0; index < burst; index++) {
                    registry.fanout(store.append(taskId, SseEventType.TASK_PROGRESS,
                            new TaskProgressData(taskId, 10, "step")));
                }
            });

            publishing.get(2, TimeUnit.SECONDS);
        } finally {
            publisher.shutdownNow();
            stalled.release();
        }

        assertTrue(stalled.awaitCompleted(Duration.ofSeconds(2)));
        int stalledFrames = stalled.frames.size();
        registry.fanout(store.append(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, 10, "late")));
        assertEquals(stalledFrames, stalled.frames.size());
        assertEquals(1, stalledFrames);
    }

    @Test
    void defaultsToTheReferenceHeartbeatInterval() {
        assertEquals(Duration.ofSeconds(15), SseEmitterRegistry.DEFAULT_HEARTBEAT_INTERVAL);
        assertEquals(": heartbeat\n\n", SseEmitterRegistry.HEARTBEAT_FRAME);

        SseEmitterRegistry registry = new SseEmitterRegistry(testMapper());
        Id taskId = Id.generate();
        RecordingEmitter emitter = new RecordingEmitter();
        registry.register(taskId, emitter);
        registry.unregister(emitter);

        assertTrue(emitter.frames.isEmpty());
    }

    @Test
    void unregisterBeforeTheFirstIntervalStopsTheHeartbeat() throws InterruptedException {
        SseEmitterRegistry registry = registry(Duration.ofMillis(500));
        Id taskId = Id.generate();
        RecordingEmitter emitter = new RecordingEmitter();
        registry.register(taskId, emitter);
        registry.unregister(emitter);

        assertFalse(emitter.awaitHeartbeat(Duration.ofMillis(200)));
        assertTrue(emitter.frames.isEmpty());
    }

    @Test
    void rejectsAHeartbeatIntervalThatIsNotPositive() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new SseEmitterRegistry(testMapper(), Duration.ZERO)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new SseEmitterRegistry(testMapper(), Duration.ofMillis(-1))).errorCode());
    }

    @Test
    void sendRejectsMissingArguments() {
        SseEmitterRegistry registry = registry(LONG_INTERVAL);
        RecordingEmitter emitter = new RecordingEmitter();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> registry.send(emitter, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> registry.send(emitter, null, "data")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> registry.send(emitter, SseEventType.TASK_PROGRESS, null)).errorCode());
    }

    private static SseEmitterRegistry registry(Duration heartbeatInterval) {
        return new SseEmitterRegistry(testMapper(), heartbeatInterval);
    }

    private static ObjectMapper testMapper() {
        SimpleModule module = new SimpleModule("test-instant");
        module.addSerializer(Instant.class, new JsonSerializer<>() {
            @Override
            public void serialize(Instant value, JsonGenerator generator, SerializerProvider serializers)
                    throws IOException {
                generator.writeString(DateTimeFormatter.ISO_INSTANT.format(value));
            }
        });
        return new ObjectMapper().registerModule(module);
    }

    private static class RecordingEmitter extends SseEmitter {

        protected final List<String> frames = new CopyOnWriteArrayList<>();
        protected final CountDownLatch completed = new CountDownLatch(1);
        private final Object monitor = new Object();
        private final List<Runnable> heartbeatListeners = new CopyOnWriteArrayList<>();
        private int heartbeats;

        @Override
        public void send(Set<DataWithMediaType> items) throws IOException {
            synchronized (monitor) {
                for (DataWithMediaType item : items) {
                    String frame = String.valueOf(item.getData());
                    frames.add(frame);
                    if (SseEmitterRegistry.HEARTBEAT_FRAME.equals(frame)) {
                        heartbeats++;
                        heartbeatListeners.forEach(Runnable::run);
                    }
                }
                monitor.notifyAll();
            }
        }

        @Override
        public void complete() {
            completed.countDown();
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

        boolean awaitHeartbeat(Duration timeout) throws InterruptedException {
            CountDownLatch heartbeat = new CountDownLatch(1);
            heartbeatListeners.add(heartbeat::countDown);
            synchronized (monitor) {
                if (heartbeats > 0) {
                    return true;
                }
            }
            return heartbeat.await(timeout.toMillis(), TimeUnit.MILLISECONDS);
        }
    }

    private static final class StallingEmitter extends RecordingEmitter {

        private final CountDownLatch firstWrite = new CountDownLatch(1);
        private final CountDownLatch released = new CountDownLatch(1);

        @Override
        public void send(Set<DataWithMediaType> items) throws IOException {
            try {
                firstWrite.countDown();
                released.await();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IOException(interrupted);
            }
            super.send(items);
        }

        boolean awaitFirstWrite(Duration timeout) throws InterruptedException {
            return firstWrite.await(timeout.toMillis(), TimeUnit.MILLISECONDS);
        }

        void release() {
            released.countDown();
        }
    }
}
