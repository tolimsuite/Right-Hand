package cn.tolim.righthand.consumer.skill;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.skill.dto.SkillInvocationRequests;
import cn.tolim.righthand.application.core.skill.service.ISkillCatalogService;
import cn.tolim.righthand.application.core.skill.service.ISkillInvocationService;
import cn.tolim.righthand.application.core.skill.service.SkillRuntimeEventHub;
import cn.tolim.righthand.application.core.skill.vo.SkillInvocationVO;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.communal.integration.crypto.annotation.CryptoIgnore;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping(API_PATH + "/user/skill/execution")
@RequiredArgsConstructor
@Tag(name = "Skill Runtime")
public class SkillRuntimeController {
    private static final long SSE_TIMEOUT_MILLIS = 90L * 1000L;
    private static final String SOURCE_HEADER = "X-RightHand-Invoke-Source";
    private static final int EVENT_POLLER_THREADS =
            Math.max(4, Math.min(32, Runtime.getRuntime().availableProcessors() * 2));
    private static final ScheduledExecutorService EVENT_POLLER =
            Executors.newScheduledThreadPool(EVENT_POLLER_THREADS, runnable -> {
                Thread thread = new Thread(runnable, "skill-runtime-event-poller");
                thread.setDaemon(true);
                return thread;
            });

    private final ISkillInvocationService invocationService;
    private final ISkillCatalogService catalogService;
    private final SkillRuntimeEventHub eventHub;

    @PostMapping("/catalog")
    @Anonymous
    @Operation(summary = "List callable Skill Runtime entrypoints")
    public AjaxResult catalog() {
        return AjaxResult.success(catalogService.listEntrypoints());
    }

    @PostMapping("/invoke")
    @Operation(
            summary = "Invoke the entry Skill",
            description = "Coalesces in-progress Web/API/CLI calls with the same principal and idempotency key")
    public AjaxResult invoke(
            @Valid @RequestBody SkillInvocationRequests.InvokeRequest request,
            @RequestHeader(value = SOURCE_HEADER, defaultValue = "WEB") String invokeSource) {
        return AjaxResult.success(invocationService.invoke(
                request, SecurityUtils.getUserId(), SecurityUtils.getUsername(), invokeSource));
    }

    @PostMapping("/input/respond")
    @Operation(
            summary = "Submit a dynamic clarification answer",
            description = "Answers must bind to requestId, context version, and a question structure digest")
    public AjaxResult respond(@Valid @RequestBody SkillInvocationRequests.RespondRequest request) {
        return AjaxResult.success(
                invocationService.respond(request, SecurityUtils.getUserId(), SecurityUtils.getUsername()));
    }

    @PostMapping("/run/detail")
    @Operation(
            summary = "Query a Runtime Run",
            description = "Media status and billing status are derived from the associated right_hand_media_task")
    public AjaxResult detail(@Valid @RequestBody SkillInvocationRequests.RunRequest request) {
        return AjaxResult.success(invocationService.getRun(request.getRunId(), SecurityUtils.getUserId()));
    }

    @PostMapping("/run/history")
    @Operation(
            summary = "Paginated recovery of Runtime session history",
            description =
                    "Returns historical Runs only within the scope of the current user, project, series, and Skill")
    public AjaxResult history(@Valid @RequestBody SkillInvocationRequests.HistoryRequest request) {
        return AjaxResult.success(invocationService.listHistory(request, SecurityUtils.getUserId()));
    }

    @PostMapping("/run/events")
    @Operation(
            summary = "Paginated recovery of Runtime events",
            description =
                    "afterSeq is an exclusive cursor; stage and content deltas resume by seq, while model-exposed creative reasoning is streamed in real time only")
    public AjaxResult events(@Valid @RequestBody SkillInvocationRequests.EventPageRequest request) {
        Long userId = SecurityUtils.getUserId();
        return AjaxResult.success(Map.of(
                "data", invocationService.listEvents(request, userId),
                "run", invocationService.getRun(request.getRunId(), userId)));
    }

    @PostMapping(value = "/run/events/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @CryptoIgnore
    @Operation(
            summary = "Subscribes to the Runtime SSE",
            description =
                    "Replays persisted events after afterSeq first, then pushes content, stage, and terminal state in real time; creative reasoning deltas are not persisted")
    public ResponseEntity<SseEmitter> stream(@Valid @RequestBody SkillInvocationRequests.EventPageRequest request) {
        Long userId = SecurityUtils.getUserId();
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MILLIS);
        RuntimeStream stream = new RuntimeStream(
                emitter, request.getRunId(), Math.max(0L, request.getAfterSeq() == null ? 0L : request.getAfterSeq()));
        emitter.onTimeout(stream::complete);
        emitter.onCompletion(stream::close);
        emitter.onError(ignored -> stream.close());
        try {
            stream.bind(eventHub.subscribe(request.getRunId(), stream::acceptLive));
            invocationService.getRun(request.getRunId(), userId);
            stream.sendNamed("connected", Map.of("runId", request.getRunId(), "afterSeq", stream.lastSeq.get()));
            int replayPageSize =
                    Math.min(200, Math.max(1, request.getPageSize() == null ? 100 : request.getPageSize()));
            replayPersistedEvents(stream, userId, replayPageSize);
            if (!stream.activateLive(() -> replayPersistedEvents(stream, userId, 200))) {
                stream.sendNamed("reconnect_required", Map.of("runId", stream.runId, "afterSeq", stream.lastSeq.get()));
                stream.complete();
            } else {
                SkillInvocationVO snapshot = invocationService.getRun(request.getRunId(), userId);
                stream.sendNamed("snapshot", snapshot);
                stream.enableTerminalClose();
                stream.bindPolling(EVENT_POLLER.scheduleWithFixedDelay(
                        () -> pollPersistedEvents(stream, userId), 2L, 2L, TimeUnit.SECONDS));
                if (isTerminal(snapshot.getStatus()) || stream.terminalSeen.get()) {
                    stream.complete();
                }
            }
        } catch (RuntimeException error) {
            stream.close();
            throw error;
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setCacheControl("no-cache");
        headers.set("X-Accel-Buffering", "no");
        headers.setConnection("keep-alive");
        headers.setContentType(MediaType.TEXT_EVENT_STREAM);
        return ResponseEntity.ok().headers(headers).body(emitter);
    }

    @PostMapping("/run/cancel")
    @Operation(
            summary = "Cancel a Runtime Run",
            description = "Cancels the linked existing media task and reuses its billing finalization")
    public AjaxResult cancel(@Valid @RequestBody SkillInvocationRequests.RunRequest request) {
        invocationService.cancel(request.getRunId(), SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success();
    }

    private static boolean isTerminal(String status) {
        return "SUCCEEDED".equals(status) || "FAILED".equals(status) || "CANCELED".equals(status);
    }

    private void replayPersistedEvents(RuntimeStream stream, Long userId, int pageSize) {
        while (!stream.completed.get()) {
            SkillInvocationRequests.EventPageRequest replay = new SkillInvocationRequests.EventPageRequest();
            replay.setRunId(stream.runId);
            replay.setAfterSeq(stream.lastSeq.get());
            replay.setPageSize(pageSize);
            List<SkillInvocationVO.EventView> events = invocationService.listEvents(replay, userId);
            if (events.isEmpty()) {
                return;
            }
            events.forEach(stream::send);
            if (events.size() < pageSize) {
                return;
            }
        }
    }

    private void pollPersistedEvents(RuntimeStream stream, Long userId) {
        if (stream.completed.get()) {
            return;
        }
        try {
            SkillInvocationRequests.EventPageRequest request = new SkillInvocationRequests.EventPageRequest();
            request.setRunId(stream.runId);
            request.setAfterSeq(stream.lastSeq.get());
            request.setPageSize(200);
            invocationService.listEvents(request, userId).forEach(stream::send);
            if (stream.completed.get()) {
                return;
            }
            long now = System.currentTimeMillis();
            long previousHeartbeat = stream.lastHeartbeatMillis.get();
            if (now - previousHeartbeat >= 15000L && stream.lastHeartbeatMillis.compareAndSet(previousHeartbeat, now)) {
                SkillInvocationVO snapshot = invocationService.getRun(stream.runId, userId);
                stream.sendNamed("heartbeat", Map.of("runId", stream.runId, "afterSeq", stream.lastSeq.get()));
                if (isTerminal(snapshot.getStatus())) {
                    stream.sendNamed("snapshot", snapshot);
                    stream.complete();
                }
            }
        } catch (RuntimeException error) {
            stream.sendNamed("reconnect_required", Map.of("runId", stream.runId, "afterSeq", stream.lastSeq.get()));
            stream.complete();
        }
    }

    private static final class RuntimeStream {
        private final SseEmitter emitter;
        private final Long runId;
        private final AtomicLong lastSeq;
        private final AtomicLong lastHeartbeatMillis = new AtomicLong(System.currentTimeMillis());
        private final AtomicBoolean completed = new AtomicBoolean(false);
        private final AtomicBoolean terminalSeen = new AtomicBoolean(false);
        private final Object sendLock = new Object();
        private final Object liveLock = new Object();
        private final Queue<SkillInvocationVO.EventView> bufferedLiveEvents = new ConcurrentLinkedQueue<>();
        private final AtomicReference<AutoCloseable> subscription = new AtomicReference<>();
        private final AtomicReference<ScheduledFuture<?>> polling = new AtomicReference<>();
        private boolean liveActivated;
        private boolean closeOnTerminal;
        private boolean liveBufferOverflow;
        private int bufferedLiveChars;
        private static final int MAX_BUFFERED_LIVE_EVENTS = 256;
        private static final int MAX_BUFFERED_LIVE_CHARS = 512 * 1024;

        private RuntimeStream(SseEmitter emitter, Long runId, long afterSeq) {
            this.emitter = emitter;
            this.runId = runId;
            this.lastSeq = new AtomicLong(afterSeq);
        }

        private void bind(AutoCloseable closeable) {
            subscription.set(closeable);
            if (completed.get() && subscription.compareAndSet(closeable, null)) {
                try {
                    closeable.close();
                } catch (Exception ignored) {
                }
            }
        }

        private void bindPolling(ScheduledFuture<?> future) {
            polling.set(future);
            if (completed.get() && polling.compareAndSet(future, null)) {
                future.cancel(false);
            }
        }

        private void send(SkillInvocationVO.EventView event) {
            synchronized (sendLock) {
                if (completed.get()) {
                    return;
                }
                if (event.getSeq() != null && event.getSeq() <= lastSeq.get()) {
                    return;
                }
                if (!sendNamedLocked(event.getEventType(), event)) {
                    return;
                }
                if (event.getSeq() != null) {
                    lastSeq.set(event.getSeq());
                }
                if ("terminal".equals(event.getEventType())) {
                    terminalSeen.set(true);
                    if (closeOnTerminal) {
                        complete();
                    }
                }
            }
        }

        private void acceptLive(SkillInvocationVO.EventView event) {
            synchronized (liveLock) {
                if (completed.get()) {
                    return;
                }
                if (!liveActivated) {
                    int eventChars = event.getPayloadJson() == null
                            ? 0
                            : event.getPayloadJson().length();
                    if (liveBufferOverflow
                            || bufferedLiveEvents.size() >= MAX_BUFFERED_LIVE_EVENTS
                            || bufferedLiveChars + eventChars > MAX_BUFFERED_LIVE_CHARS) {
                        liveBufferOverflow = true;
                        bufferedLiveEvents.clear();
                        bufferedLiveChars = 0;
                        return;
                    }
                    bufferedLiveEvents.add(event);
                    bufferedLiveChars += eventChars;
                    return;
                }
                sendLive(event);
            }
        }

        private boolean activateLive(Runnable finalCatchUp) {
            synchronized (liveLock) {
                if (completed.get() || liveBufferOverflow) {
                    bufferedLiveEvents.clear();
                    bufferedLiveChars = 0;
                    return false;
                }
                finalCatchUp.run();
                SkillInvocationVO.EventView event;
                while (!completed.get() && (event = bufferedLiveEvents.poll()) != null) {
                    sendLive(event);
                }
                bufferedLiveChars = 0;
                liveActivated = true;
                return !completed.get();
            }
        }

        private void enableTerminalClose() {
            synchronized (sendLock) {
                closeOnTerminal = true;
            }
        }

        private void sendLive(SkillInvocationVO.EventView event) {
            send(event);
        }

        private void sendNamed(String event, Object data) {
            synchronized (sendLock) {
                sendNamedLocked(event, data);
            }
        }

        private boolean sendNamedLocked(String event, Object data) {
            if (completed.get()) {
                return false;
            }
            try {
                emitter.send(SseEmitter.event().name(event).data(data));
                return true;
            } catch (IOException | IllegalStateException error) {
                complete();
                return false;
            }
        }

        private void complete() {
            if (completed.compareAndSet(false, true)) {
                closeSubscription();
                emitter.complete();
            }
        }

        private void close() {
            completed.set(true);
            closeSubscription();
        }

        private void closeSubscription() {
            bufferedLiveEvents.clear();
            ScheduledFuture<?> future = polling.getAndSet(null);
            if (future != null) {
                future.cancel(false);
            }
            AutoCloseable closeable = subscription.getAndSet(null);
            if (closeable == null) {
                return;
            }
            try {
                closeable.close();
            } catch (Exception ignored) {
            }
        }
    }
}
