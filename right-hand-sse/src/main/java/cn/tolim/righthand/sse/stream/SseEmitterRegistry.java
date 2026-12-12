package cn.tolim.righthand.sse.stream;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter.DataWithMediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import cn.tolim.righthand.sse.event.SseEvent;
import cn.tolim.righthand.sse.event.SseEventType;
import cn.tolim.righthand.sse.event.TaskStatusData;

public final class SseEmitterRegistry {

    // Ported from open-ai-canvas (MIT), backend/internal/handler/agent.go (15s ": heartbeat" comment frame).
    static final String HEARTBEAT_FRAME = ": heartbeat\n\n";
    static final Duration DEFAULT_HEARTBEAT_INTERVAL = Duration.ofSeconds(15);

    private final Map<Id, CopyOnWriteArrayList<SseSubscription>> subscriptions = new ConcurrentHashMap<>();
    private final Map<SseEmitter, SseSubscription> byEmitter = new ConcurrentHashMap<>();
    private final Map<SseEmitter, ScheduledFuture<?>> heartbeats = new ConcurrentHashMap<>();
    private final ScheduledExecutorService heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(
            runnable -> {
                Thread thread = new Thread(runnable, "sse-heartbeat");
                thread.setDaemon(true);
                return thread;
            });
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
        emitter.onCompletion(() -> unregister(taskId, emitter));
        emitter.onTimeout(() -> unregister(taskId, emitter));
        emitter.onError(error -> unregister(taskId, emitter));
        startHeartbeat(subscription);
        return subscription;
    }

    public void unregister(Id taskId, SseEmitter emitter) {
        SseSubscription subscription = byEmitter.remove(emitter);
        if (subscription != null) {
            remove(taskId, subscription);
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
        heartbeats.put(subscription.emitter, heartbeatExecutor.scheduleAtFixedRate(
                () -> heartbeat(subscription), intervalMillis, intervalMillis, TimeUnit.MILLISECONDS));
    }

    private void heartbeat(SseSubscription subscription) {
        try {
            subscription.sendComment();
        } catch (IOException | IllegalStateException disconnected) {
            unregister(subscription.taskId, subscription.emitter);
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
        return status == TaskStatus.SUCCEEDED || status == TaskStatus.FAILED;
    }

    final class SseSubscription {

        private final Id taskId;
        private final SseEmitter emitter;
        private final List<SseEvent> pending = new ArrayList<>();
        private long lastSentSeq;
        private boolean replaying;
        private boolean completeAtHandoff;
        private volatile boolean closed;

        private SseSubscription(Id taskId, SseEmitter emitter, boolean replaying) {
            this.taskId = taskId;
            this.emitter = emitter;
            this.replaying = replaying;
        }

        private synchronized void sendEvent(SseEvent event) throws IOException {
            if (closed || event.seq() <= lastSentSeq) {
                return;
            }
            writeFrame(emitter, eventFrame(event));
            lastSentSeq = event.seq();
        }

        private synchronized void sendFrame(SseEventType type, Object data) throws IOException {
            if (closed) {
                return;
            }
            writeFrame(emitter, dataFrame(type, data));
        }

        private synchronized void sendComment() throws IOException {
            if (closed) {
                throw new IllegalStateException("subscription closed");
            }
            writeFrame(emitter, HEARTBEAT_FRAME);
        }

        // Live delivery tracks the last sent seq: events already replayed are dropped, gaps stay impossible.
        private synchronized void deliver(SseEvent event, boolean terminal) {
            if (closed) {
                return;
            }
            if (replaying) {
                if (event.seq() > lastSentSeq) {
                    pending.add(event);
                }
                completeAtHandoff = completeAtHandoff || terminal;
                return;
            }
            if (writeLive(event) && terminal) {
                completeSubscription(this);
            }
        }

        private synchronized void finishReplay() {
            replaying = false;
            if (closed) {
                pending.clear();
                return;
            }
            List<SseEvent> buffered = List.copyOf(pending);
            pending.clear();
            for (SseEvent event : buffered) {
                if (!writeLive(event)) {
                    return;
                }
            }
            if (completeAtHandoff) {
                completeSubscription(this);
            }
        }

        private boolean writeLive(SseEvent event) {
            try {
                sendEvent(event);
                return true;
            } catch (IOException | IllegalStateException failure) {
                closed = true;
                disconnected(this);
                return false;
            }
        }

        private synchronized boolean markCompleted() {
            boolean wasClosed = closed;
            closed = true;
            pending.clear();
            return wasClosed;
        }
    }
}
