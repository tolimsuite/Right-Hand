package cn.tolim.righthand.sse.stream;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter.DataWithMediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import cn.tolim.righthand.sse.event.SseEvent;
import cn.tolim.righthand.sse.event.SseEventType;
import cn.tolim.righthand.sse.event.TaskStatusData;
import cn.tolim.righthand.sse.store.SseEventStore;

public final class SseEmitterRegistry {

    // Ported from open-ai-canvas (MIT), backend/internal/handler/agent.go (15s ": heartbeat" comment frame).
    static final String HEARTBEAT_FRAME = ": heartbeat\n\n";
    static final Duration DEFAULT_HEARTBEAT_INTERVAL = Duration.ofSeconds(15);
    static final int MAX_PENDING_EVENTS = SseEventStore.RETAINED_EVENTS_PER_TASK;

    private static final Logger log = LoggerFactory.getLogger(SseEmitterRegistry.class);

    private final Map<Id, CopyOnWriteArrayList<SseSubscription>> subscriptions = new ConcurrentHashMap<>();
    private final Map<SseEmitter, SseSubscription> byEmitter = new ConcurrentHashMap<>();
    private final Map<SseEmitter, ScheduledFuture<?>> heartbeats = new ConcurrentHashMap<>();
    private final ScheduledExecutorService heartbeatScheduler = Executors.newSingleThreadScheduledExecutor(
            runnable -> {
                Thread thread = new Thread(runnable, "sse-heartbeat");
                thread.setDaemon(true);
                return thread;
            });
    // Writes block on slow clients, so they run on virtual threads instead of the publishing worker.
    private final ExecutorService deliveryExecutor = Executors.newThreadPerTaskExecutor(
            Thread.ofVirtual().name("sse-delivery-", 0).factory());
    private final ObjectMapper mapper;
    private final Duration heartbeatInterval;

    public SseEmitterRegistry(ObjectMapper mapper, Duration heartbeatInterval) {
        this.mapper = Validate.notNull(mapper, "mapper");
        this.heartbeatInterval = Validate.notNull(heartbeatInterval, "heartbeatInterval");
        Validate.isTrue(!heartbeatInterval.isNegative() && !heartbeatInterval.isZero(),
                CommunalErrorCode.INVALID_ARGUMENT, "heartbeatInterval");
    }

    public SseEmitterRegistry(ObjectMapper mapper) {
        this(mapper, DEFAULT_HEARTBEAT_INTERVAL);
    }

    public void register(Id taskId, SseEmitter emitter) {
        subscribe(taskId, emitter, false);
    }

    // The replaying subscription buffers live events until finishReplay, keeping one ordered writer per task.
    SseSubscription subscribeForReplay(Id taskId, SseEmitter emitter) {
        return subscribe(taskId, emitter, true);
    }

    private SseSubscription subscribe(Id taskId, SseEmitter emitter, boolean replaying) {
        Validate.notNull(taskId, "taskId");
        Validate.notNull(emitter, "emitter");
        SseSubscription subscription = new SseSubscription(taskId, emitter, replaying);
        subscriptions.computeIfAbsent(taskId, ignored -> new CopyOnWriteArrayList<>()).add(subscription);
        byEmitter.put(emitter, subscription);
        emitter.onCompletion(() -> unregister(emitter));
        emitter.onTimeout(() -> unregister(emitter));
        emitter.onError(error -> unregister(emitter));
        startHeartbeat(subscription);
        return subscription;
    }

    public void unregister(SseEmitter emitter) {
        SseSubscription subscription = byEmitter.remove(emitter);
        if (subscription != null) {
            subscription.close();
            remove(subscription.taskId, subscription);
        }
        cancelHeartbeat(emitter);
    }

    void finishReplay(SseSubscription subscription) {
        Validate.notNull(subscription, "subscription");
        subscription.finishReplay();
    }

    public void fanout(SseEvent event) {
        Validate.notNull(event, "event");
        boolean terminal = isTerminal(event);
        for (SseSubscription subscription : registered(event.taskId())) {
            subscription.deliver(event, terminal);
        }
    }

    public void send(SseEmitter emitter, SseEvent event) throws IOException {
        Validate.notNull(emitter, "emitter");
        Validate.notNull(event, "event");
        SseSubscription subscription = byEmitter.get(emitter);
        if (subscription != null) {
            subscription.sendEvent(event);
            return;
        }
        writeFrame(emitter, eventFrame(event));
    }

    public void send(SseEmitter emitter, SseEventType type, Object data) throws IOException {
        Validate.notNull(emitter, "emitter");
        Validate.notNull(type, "type");
        Validate.notNull(data, "data");
        SseSubscription subscription = byEmitter.get(emitter);
        if (subscription != null) {
            subscription.sendFrame(type, data);
            return;
        }
        writeFrame(emitter, dataFrame(type, data));
    }

    public void complete(Id taskId) {
        CopyOnWriteArrayList<SseSubscription> registered = subscriptions.remove(taskId);
        if (registered == null) {
            return;
        }
        for (SseSubscription subscription : registered) {
            completeSubscription(subscription);
        }
    }

    void completeSubscription(SseSubscription subscription) {
        Validate.notNull(subscription, "subscription");
        boolean alreadyClosed = subscription.markCompleted();
        remove(subscription.taskId, subscription);
        byEmitter.remove(subscription.emitter);
        cancelHeartbeat(subscription.emitter);
        if (!alreadyClosed) {
            subscription.emitter.complete();
        }
    }

    private void remove(Id taskId, SseSubscription subscription) {
        CopyOnWriteArrayList<SseSubscription> registered = subscriptions.get(taskId);
        if (registered != null) {
            registered.remove(subscription);
            if (registered.isEmpty()) {
                subscriptions.remove(taskId, registered);
            }
        }
    }

    private void disconnected(SseSubscription subscription) {
        remove(subscription.taskId, subscription);
        byEmitter.remove(subscription.emitter);
        cancelHeartbeat(subscription.emitter);
    }

    private void startHeartbeat(SseSubscription subscription) {
        long intervalMillis = heartbeatInterval.toMillis();
        heartbeats.put(subscription.emitter, heartbeatScheduler.scheduleAtFixedRate(
                () -> deliveryExecutor.execute(() -> heartbeat(subscription)),
                intervalMillis, intervalMillis, TimeUnit.MILLISECONDS));
    }

    private void heartbeat(SseSubscription subscription) {
        try {
            subscription.sendHeartbeat();
        } catch (IOException | IllegalStateException disconnected) {
            unregister(subscription.emitter);
        }
    }

    private void cancelHeartbeat(SseEmitter emitter) {
        ScheduledFuture<?> heartbeat = heartbeats.remove(emitter);
        if (heartbeat != null) {
            heartbeat.cancel(false);
        }
    }

    private List<SseSubscription> registered(Id taskId) {
        List<SseSubscription> registered = subscriptions.get(taskId);
        return registered == null ? List.of() : registered;
    }

    private String eventFrame(SseEvent event) {
        return "id: " + event.seq() + "\nevent: " + event.type().code() + "\ndata: " + json(event.data()) + "\n\n";
    }

    private String dataFrame(SseEventType type, Object data) {
        return "event: " + type.code() + "\ndata: " + json(data) + "\n\n";
    }

    private String json(Object data) {
        try {
            return mapper.writeValueAsString(data);
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private static void writeFrame(SseEmitter emitter, String frame) throws IOException {
        emitter.send(Set.of(new DataWithMediaType(frame, MediaType.TEXT_PLAIN)));
    }

    static boolean isTerminal(SseEvent event) {
        return event.type() == SseEventType.TASK_STATUS
                && event.data() instanceof TaskStatusData data
                && isTerminal(data.status());
    }

    static boolean isTerminal(TaskStatus status) {
        return status == TaskStatus.SUCCEEDED || status == TaskStatus.FAILED
                || status == TaskStatus.CANCELLED;
    }

    final class SseSubscription {

        private final Id taskId;
        private final SseEmitter emitter;
        private final ArrayDeque<SseEvent> queue = new ArrayDeque<>();
        private long lastSentSeq;
        private boolean replaying;
        private boolean draining;
        private boolean pendingCompletion;
        private boolean overflowed;
        private volatile boolean closed;

        private SseSubscription(Id taskId, SseEmitter emitter, boolean replaying) {
            this.taskId = taskId;
            this.emitter = emitter;
            this.replaying = replaying;
        }

        private void sendEvent(SseEvent event) throws IOException {
            synchronized (this) {
                if (closed || event.seq() <= lastSentSeq) {
                    return;
                }
                lastSentSeq = event.seq();
            }
            writeFrame(emitter, eventFrame(event));
        }

        private void sendFrame(SseEventType type, Object data) throws IOException {
            synchronized (this) {
                if (closed) {
                    return;
                }
            }
            writeFrame(emitter, dataFrame(type, data));
        }

        // The write stays outside the lock so a blocked client cannot stall fan-out or other writers.
        private void sendHeartbeat() throws IOException {
            synchronized (this) {
                if (closed || replaying || draining) {
                    return;
                }
            }
            writeFrame(emitter, HEARTBEAT_FRAME);
        }

        private synchronized void deliver(SseEvent event, boolean terminal) {
            if (closed || overflowed) {
                return;
            }
            if (event.seq() > lastSentSeq) {
                if (queue.size() >= MAX_PENDING_EVENTS) {
                    overflow();
                    return;
                }
                queue.addLast(event);
            }
            pendingCompletion = pendingCompletion || terminal;
            if (!replaying && (!queue.isEmpty() || pendingCompletion)) {
                startDrain();
            }
        }

        private synchronized void finishReplay() {
            replaying = false;
            if (closed) {
                queue.clear();
                return;
            }
            while (!queue.isEmpty() && queue.peekFirst().seq() <= lastSentSeq) {
                queue.removeFirst();
            }
            if (!queue.isEmpty() || pendingCompletion) {
                startDrain();
            }
        }

        private synchronized void close() {
            closed = true;
            queue.clear();
        }

        private synchronized boolean markCompleted() {
            boolean wasClosed = closed;
            closed = true;
            queue.clear();
            return wasClosed;
        }

        private void startDrain() {
            if (draining || replaying) {
                return;
            }
            draining = true;
            deliveryExecutor.execute(this::drain);
        }

        // A consumer that fell further behind than the replay window cannot recover, so it is closed to resync.
        private void overflow() {
            log.warn("sse subscription dropped taskId={} reason=slow-consumer pending={}", taskId.value(),
                    MAX_PENDING_EVENTS);
            overflowed = true;
            queue.clear();
            pendingCompletion = true;
            if (!replaying) {
                startDrain();
            }
        }

        private void drain() {
            while (true) {
                SseEvent next;
                boolean complete;
                synchronized (this) {
                    if (closed) {
                        queue.clear();
                        draining = false;
                        return;
                    }
                    next = queue.pollFirst();
                    complete = next == null && pendingCompletion;
                    if (next == null && !complete) {
                        draining = false;
                        return;
                    }
                }
                if (complete) {
                    completeSubscription(this);
                    return;
                }
                if (!writeLive(next)) {
                    return;
                }
            }
        }

        private boolean writeLive(SseEvent event) {
            try {
                writeFrame(emitter, eventFrame(event));
                synchronized (this) {
                    lastSentSeq = Math.max(lastSentSeq, event.seq());
                }
                return true;
            } catch (IOException | IllegalStateException failure) {
                closed = true;
                disconnected(this);
                return false;
            }
        }
    }
}
