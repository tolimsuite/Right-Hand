package cn.tolim.righthand.sse.stream;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import cn.tolim.righthand.sse.event.SseEvent;
import cn.tolim.righthand.sse.event.SseEventType;
import cn.tolim.righthand.sse.event.TaskSnapshotData;
import cn.tolim.righthand.sse.store.SseEventStore;

public final class SseBroadcastService {

    // Sequence assignment and fan-out must stay in the same order per task even when publishers race.
    private static final Object[] TASK_LOCKS = taskLocks(64);

    private final SseEventStore store;
    private final SseEmitterRegistry registry;
    private SseEventRelay relay;

    public SseBroadcastService(SseEventStore store, SseEmitterRegistry registry) {
        this(store, registry, SseEventRelay.NONE);
    }

    public SseBroadcastService(SseEventStore store, SseEmitterRegistry registry, SseEventRelay relay) {
        this.store = Validate.notNull(store, "store");
        this.registry = Validate.notNull(registry, "registry");
        this.relay = Validate.notNull(relay, "relay");
    }

    // The cross-instance relay is attached once at startup, after the Redis transport is built.
    public void attachRelay(SseEventRelay next) {
        Validate.notNull(next, "relay");
        Validate.isTrue(relay == SseEventRelay.NONE, CommunalErrorCode.INVALID_ARGUMENT, "relay");
        this.relay = next;
    }

    public SseEvent appendAndBroadcast(Id taskId, SseEventType type, Object data) {
        Validate.notNull(taskId, "taskId");
        synchronized (TASK_LOCKS[Math.floorMod(taskId.hashCode(), TASK_LOCKS.length)]) {
            SseEvent event = store.append(taskId, type, data);
            registry.fanout(event);
            // Publishing under the task lock keeps every instance receiving events in sequence order.
            relay.publish(event);
            return event;
        }
    }

    public List<SseEvent> replay(Id taskId, long lastEventId) {
        Validate.range(lastEventId, "lastEventId", 0, Long.MAX_VALUE);
        return store.after(Validate.notNull(taskId, "taskId"), lastEventId);
    }

    public List<SseEvent> replay(Id taskId, String after, String lastEventId) {
        return replay(taskId, SseCursor.resolve(after, lastEventId));
    }

    public long earliestSeq(Id taskId) {
        return store.earliestSeq(Validate.notNull(taskId, "taskId"));
    }

    // Ported from open-ai-canvas (MIT), backend/internal/handler/agent.go: replay past the cursor, then stream live.
    public void stream(Id taskId, SseEmitter emitter, long lastEventId, Object snapshot) {
        Validate.notNull(taskId, "taskId");
        Validate.notNull(emitter, "emitter");
        Validate.notNull(snapshot, "snapshot");
        Validate.range(lastEventId, "lastEventId", 0, Long.MAX_VALUE);
        SseEmitterRegistry.SseSubscription subscription = registry.subscribeForReplay(taskId, emitter);
        boolean terminal = false;
        try {
            // Contract v1.1 fixes task.snapshot as the first frame; it carries no id and never advances the cursor.
            registry.send(emitter, SseEventType.TASK_SNAPSHOT, snapshot);
            for (SseEvent event : replay(taskId, lastEventId)) {
                registry.send(emitter, event);
                terminal = terminal || SseEmitterRegistry.isTerminal(event);
            }
        } catch (IOException disconnected) {
            // A failed write leaves the async request open, so the subscription is closed instead of unregistered.
            registry.completeSubscription(subscription);
            return;
        } catch (BizException failure) {
            registry.unregister(emitter);
            throw failure;
        } finally {
            registry.finishReplay(subscription);
        }
        if (terminal || isTerminalSnapshot(snapshot)) {
            registry.completeSubscription(subscription);
        }
    }

    private static boolean isTerminalSnapshot(Object snapshot) {
        return snapshot instanceof TaskSnapshotData data && SseEmitterRegistry.isTerminal(data.status());
    }

    private static Object[] taskLocks(int count) {
        Object[] locks = new Object[count];
        Arrays.setAll(locks, ignored -> new Object());
        return locks;
    }
}
