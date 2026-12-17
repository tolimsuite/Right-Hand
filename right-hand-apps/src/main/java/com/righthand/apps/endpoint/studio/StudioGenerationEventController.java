package com.righthand.apps.endpoint.studio;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.studio.service.event.StudioGenerationJobEventBroker;
import com.righthand.studio.service.event.StudioGenerationJobEventPage;
import com.righthand.studio.service.event.StudioGenerationJobEventService;
import com.righthand.studio.service.event.StudioGenerationJobEventSubscription;
import com.righthand.studio.service.event.StudioGenerationJobEventView;
import com.righthand.studio.service.generation.StudioGenerationJobStatus;
import com.righthand.studio.service.generation.StudioGenerationJobView;
import com.righthand.studio.service.generation.StudioGenerationService;
import com.righthand.support.error.ValidationException;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/studio")
public class StudioGenerationEventController {
    private static final int REPLAY_PAGE_SIZE = 100;
    private static final long STREAM_TIMEOUT_MS = 300_000L;
    private static final long STREAM_REFRESH_INTERVAL_MS = 1_000L;
    private static final String JOB_EVENT_NAME = "job";

    private final StudioGenerationService generationService;
    private final StudioGenerationJobEventService eventService;
    private final StudioGenerationJobEventBroker eventBroker;
    private final IdentityService identityService;
    private final ObjectMapper objectMapper;
    private final ExecutorService streamExecutor;

    public StudioGenerationEventController(
            StudioGenerationService generationService,
            StudioGenerationJobEventService eventService,
            StudioGenerationJobEventBroker eventBroker,
            IdentityService identityService,
            ObjectMapper objectMapper,
            @Qualifier("studioGenerationEventExecutor") ExecutorService streamExecutor) {
        this.generationService = generationService;
        this.eventService = eventService;
        this.eventBroker = eventBroker;
        this.identityService = identityService;
        this.objectMapper = objectMapper;
        this.streamExecutor = streamExecutor;
    }

    @GetMapping(path = "/generation-jobs/{jobId}/events/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAuthority('studio:read')")
    public SseEmitter jobEvents(
            @PathVariable long jobId,
            @RequestParam(defaultValue = "0") long afterSeq,
            @RequestHeader(name = "Last-Event-ID", required = false) String lastEventId) {
        long cursor = resolveCursor(afterSeq, lastEventId);
        LocalPrincipal actor = identityService.currentPrincipal();
        generationService.getJob(jobId, actor);
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        StudioJobEventStream stream = new StudioJobEventStream(emitter, jobId, cursor, actor);
        stream.start();
        return emitter;
    }

    private static long resolveCursor(long afterSeq, String lastEventId) {
        if (lastEventId != null && !lastEventId.isBlank()) {
            long parsed;
            try {
                parsed = Long.parseLong(lastEventId.trim());
            } catch (NumberFormatException exception) {
                throw new ValidationException(
                        "INVALID_LAST_EVENT_ID", "Last-Event-ID must be a non-negative integer.");
            }
            if (parsed < 0) {
                throw new ValidationException(
                        "INVALID_LAST_EVENT_ID", "Last-Event-ID must not be negative.");
            }
            return parsed;
        }
        if (afterSeq < 0) {
            throw new ValidationException("INVALID_AFTER_SEQ", "afterSeq must not be negative.");
        }
        return afterSeq;
    }

    private Map<String, Object> toPayload(StudioGenerationJobEventView event) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("seq", event.seq());
        payload.put("eventType", event.eventType());
        payload.put("jobStatus", event.jobStatus());
        payload.put("createdAt", event.createdAt());
        payload.put("job", readSnapshot(event));
        return payload;
    }

    private JsonNode readSnapshot(StudioGenerationJobEventView event) {
        if (event.dataJson() == null || event.dataJson().isBlank()) {
            throw new IllegalStateException(
                    "Studio generation job event has no snapshot: seq=" + event.seq());
        }
        try {
            return objectMapper.readTree(event.dataJson());
        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "Studio generation job event snapshot is not valid JSON: seq=" + event.seq(),
                    exception);
        }
    }

    private final class StudioJobEventStream {
        private final SseEmitter emitter;
        private final long jobId;
        private final LocalPrincipal actor;
        private final BlockingQueue<Boolean> signals = new LinkedBlockingQueue<>(1);
        private final AtomicBoolean closed = new AtomicBoolean();
        private final AtomicBoolean normalCompletion = new AtomicBoolean();
        private final AtomicBoolean emitterCompleted = new AtomicBoolean();
        private final StudioGenerationJobEventSubscription subscription;
        private long cursor;

        private StudioJobEventStream(
                SseEmitter emitter, long jobId, long cursor, LocalPrincipal actor) {
            this.emitter = emitter;
            this.jobId = jobId;
            this.cursor = cursor;
            this.actor = actor;
            this.subscription = eventBroker.subscribe(jobId, this::signal);
            emitter.onCompletion(this::handleCompletion);
            emitter.onError(error -> handleDisconnect());
            emitter.onTimeout(this::handleTimeout);
        }

        private void start() {
            streamExecutor.execute(this::run);
        }

        private void signal() {
            if (!closed.get()) {
                signals.offer(Boolean.TRUE);
            }
        }

        private void run() {
            try {
                while (!closed.get()) {
                    cursor = drain(cursor);
                    StudioGenerationJobView job = generationService.getJob(jobId, actor);
                    if (StudioGenerationJobStatus.isTerminal(job.status())) {
                        cursor = drain(cursor);
                        if (closed.get()) {
                            return;
                        }
                        completeNormally();
                        return;
                    }
                    signals.poll(STREAM_REFRESH_INTERVAL_MS, TimeUnit.MILLISECONDS);
                }
            } catch (IOException exception) {
                handleDisconnect();
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                handleDisconnect();
            } catch (RuntimeException exception) {
                handleStreamFailure(exception);
            }
        }

        private long drain(long currentCursor) throws IOException {
            boolean hasMore = true;
            while (hasMore && !closed.get()) {
                StudioGenerationJobEventPage page =
                        eventService.listAfter(jobId, currentCursor, REPLAY_PAGE_SIZE);
                for (StudioGenerationJobEventView event : page.items()) {
                    if (closed.get()) {
                        return currentCursor;
                    }
                    try {
                        emitter.send(SseEmitter.event()
                                .id(Long.toString(event.seq()))
                                .name(JOB_EVENT_NAME)
                                .data(toPayload(event), MediaType.APPLICATION_JSON));
                    } catch (IllegalStateException exception) {
                        throw new IOException("Studio generation job stream emitter is closed.", exception);
                    }
                    currentCursor = event.seq();
                }
                hasMore = page.hasMore();
            }
            return currentCursor;
        }

        private void completeNormally() {
            normalCompletion.set(true);
            closed.set(true);
            subscription.close();
            if (emitterCompleted.compareAndSet(false, true)) {
                emitter.complete();
            }
        }

        private void handleCompletion() {
            if (normalCompletion.get()) {
                return;
            }
            handleDisconnect();
        }

        private void handleTimeout() {
            handleDisconnect();
            if (emitterCompleted.compareAndSet(false, true)) {
                emitter.complete();
            }
        }

        private void handleDisconnect() {
            if (normalCompletion.get()) {
                return;
            }
            if (closed.compareAndSet(false, true)) {
                subscription.close();
            }
        }

        private void handleStreamFailure(RuntimeException exception) {
            if (normalCompletion.get()) {
                return;
            }
            if (closed.compareAndSet(false, true)) {
                subscription.close();
                if (emitterCompleted.compareAndSet(false, true)) {
                    emitter.completeWithError(exception);
                }
            }
        }
    }
}
