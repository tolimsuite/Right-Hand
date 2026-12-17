package com.righthand.apps.endpoint.realtime;

import com.righthand.canvas.service.CanvasObjectView;
import com.righthand.canvas.service.CanvasService;
import com.righthand.canvas.service.ChangeFeed;
import com.righthand.canvas.service.OperationResult;
import com.righthand.generation.service.event.GenerationEventFeed;
import com.righthand.generation.service.event.GenerationEventView;
import com.righthand.generation.service.task.ImageGenerationService;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.realtime.service.hub.RealtimeChannels;
import com.righthand.realtime.service.hub.RealtimeHub;
import com.righthand.realtime.service.hub.RealtimeSignal;
import com.righthand.realtime.service.hub.RealtimeSubscription;
import com.righthand.support.ApiPaths;
import com.righthand.support.error.ValidationException;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping(ApiPaths.API_PATH)
public class RealtimeController {
    private static final int REPLAY_PAGE_SIZE = 100;

    private final RealtimeHub realtimeHub;
    private final ImageGenerationService generationService;
    private final CanvasService canvasService;
    private final IdentityService identityService;
    private final Executor streamExecutor;
    private final long streamTimeoutMs;

    public RealtimeController(
            RealtimeHub realtimeHub,
            ImageGenerationService generationService,
            CanvasService canvasService,
            IdentityService identityService,
            @Qualifier("realtimeStreamExecutor") Executor streamExecutor,
            @Value("${right-hand.realtime.stream-timeout-ms:300000}") long streamTimeoutMs) {
        if (streamTimeoutMs < 1) {
            throw new IllegalArgumentException(
                    "right-hand.realtime.stream-timeout-ms must be positive: " + streamTimeoutMs);
        }
        this.realtimeHub = realtimeHub;
        this.generationService = generationService;
        this.canvasService = canvasService;
        this.identityService = identityService;
        this.streamExecutor = streamExecutor;
        this.streamTimeoutMs = streamTimeoutMs;
    }

    @GetMapping(path = "/image-generations/{taskId}/events/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAuthority('generation:read')")
    public SseEmitter imageGenerationEvents(
            @PathVariable long taskId,
            @RequestParam(defaultValue = "0") long afterSeq,
            @RequestHeader(name = "Last-Event-ID", required = false) String lastEventId) {
        long cursor = resolveCursor(afterSeq, lastEventId);
        LocalPrincipal actor = identityService.currentPrincipal();
        generationService.listEvents(taskId, cursor, 1, actor);
        String channel = RealtimeChannels.imageGeneration(taskId);
        SseEmitter emitter = new SseEmitter(streamTimeoutMs);
        EventStream stream = new EventStream(
                emitter, channel, cursor, after -> readGenerationEvents(taskId, after, actor));
        stream.start();
        return emitter;
    }

    @GetMapping(path = "/workspaces/{workspaceId}/changes/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAuthority('canvas:read')")
    public SseEmitter workspaceChanges(
            @PathVariable long workspaceId,
            @RequestParam(defaultValue = "0") long afterSeq,
            @RequestHeader(name = "Last-Event-ID", required = false) String lastEventId) {
        long cursor = resolveCursor(afterSeq, lastEventId);
        LocalPrincipal actor = identityService.currentPrincipal();
        canvasService.changes(workspaceId, cursor, 1, actor);
        String channel = RealtimeChannels.workspace(workspaceId);
        SseEmitter emitter = new SseEmitter(streamTimeoutMs);
        EventStream stream = new EventStream(
                emitter, channel, cursor, after -> readWorkspaceChanges(workspaceId, after, actor));
        stream.start();
        return emitter;
    }

    private StreamPage readGenerationEvents(long taskId, long afterSeq, LocalPrincipal actor) {
        GenerationEventFeed feed = generationService.listEvents(taskId, afterSeq, REPLAY_PAGE_SIZE, actor);
        return new StreamPage(
                feed.items().stream()
                        .map(event -> new StreamEvent(event.seq(), toStreamEvent(event)))
                        .toList(),
                feed.hasMore());
    }

    private StreamPage readWorkspaceChanges(long workspaceId, long afterSeq, LocalPrincipal actor) {
        ChangeFeed feed = canvasService.changes(workspaceId, afterSeq, REPLAY_PAGE_SIZE, actor);
        return new StreamPage(
                feed.items().stream()
                        .map(operation -> new StreamEvent(operation.eventSeq(), toWorkspaceChange(operation)))
                        .toList(),
                feed.hasMore());
    }

    private static long resolveCursor(long afterSeq, String lastEventId) {
        if (lastEventId == null || lastEventId.isBlank()) {
            return afterSeq;
        }
        long parsed;
        try {
            parsed = Long.parseLong(lastEventId.trim());
        } catch (NumberFormatException exception) {
            throw new ValidationException("INVALID_LAST_EVENT_ID", "Last-Event-ID must be a non-negative integer.");
        }
        if (parsed < 0) {
            throw new ValidationException("INVALID_LAST_EVENT_ID", "Last-Event-ID must not be negative.");
        }
        return parsed;
    }

    private static ImageGenerationStreamEvent toStreamEvent(GenerationEventView event) {
        return new ImageGenerationStreamEvent(event.seq(), event.eventType(), event.createdAt());
    }

    private static WorkspaceChangeStreamEvent toWorkspaceChange(OperationResult result) {
        return new WorkspaceChangeStreamEvent(
                result.workspaceId(),
                result.revision(),
                result.eventSeq(),
                result.operationId(),
                result.objects().stream().map(RealtimeController::toStreamObject).toList());
    }

    private static WorkspaceObjectStreamView toStreamObject(CanvasObjectView view) {
        return new WorkspaceObjectStreamView(
                view.objectId(),
                view.objectType(),
                view.title(),
                view.text(),
                view.prompt(),
                view.assetId(),
                view.x(),
                view.y(),
                view.width(),
                view.height(),
                view.version(),
                view.deleted());
    }

    private record StreamEvent(long seq, Object payload) {
    }

    private record StreamPage(List<StreamEvent> items, boolean hasMore) {
        StreamPage {
            items = List.copyOf(items);
        }
    }

    @FunctionalInterface
    private interface StreamPageReader {
        StreamPage readAfter(long afterSeq);
    }

    private final class EventStream {
        private final SseEmitter emitter;
        private final StreamPageReader reader;
        private final RealtimeSubscription subscription;
        private final Object sendMonitor = new Object();
        private final AtomicBoolean drainRequested = new AtomicBoolean();
        private final AtomicBoolean closed = new AtomicBoolean();
        private final AtomicLong cursor;

        private EventStream(SseEmitter emitter, String channel, long initialCursor, StreamPageReader reader) {
            this.emitter = emitter;
            this.reader = reader;
            this.cursor = new AtomicLong(initialCursor);
            this.subscription = realtimeHub.subscribe(channel, this::onSignal);
            emitter.onCompletion(this::close);
            emitter.onError(error -> close());
            emitter.onTimeout(this::onTimeout);
        }

        private void start() {
            requestDrain();
        }

        private void onSignal(RealtimeSignal signal) {
            if (signal.seq() > cursor.get()) {
                requestDrain();
            }
        }

        private void requestDrain() {
            if (closed.get()) {
                return;
            }
            if (drainRequested.compareAndSet(false, true)) {
                streamExecutor.execute(this::drain);
            }
        }

        private void drain() {
            drainRequested.set(false);
            synchronized (sendMonitor) {
                if (closed.get()) {
                    return;
                }
                try {
                    boolean hasMore = true;
                    while (hasMore && !closed.get()) {
                        StreamPage page = reader.readAfter(cursor.get());
                        for (StreamEvent event : page.items()) {
                            if (closed.get()) {
                                return;
                            }
                            emitter.send(SseEmitter.event()
                                    .id(Long.toString(event.seq()))
                                    .data(event.payload(), MediaType.APPLICATION_JSON));
                            cursor.set(event.seq());
                        }
                        hasMore = page.hasMore();
                    }
                } catch (IOException exception) {
                    close();
                } catch (RuntimeException exception) {
                    if (closed.compareAndSet(false, true)) {
                        subscription.close();
                        emitter.completeWithError(exception);
                    }
                }
            }
        }

        private void onTimeout() {
            close();
            emitter.complete();
        }

        private void close() {
            if (closed.compareAndSet(false, true)) {
                subscription.close();
            }
        }
    }

    public record ImageGenerationStreamEvent(long seq, String eventType, Instant createdAt) {
    }

    public record WorkspaceChangeStreamEvent(
            long workspaceId,
            long revision,
            long eventSeq,
            String operationId,
            List<WorkspaceObjectStreamView> objects) {
        public WorkspaceChangeStreamEvent {
            objects = List.copyOf(objects);
        }
    }

    public record WorkspaceObjectStreamView(
            String objectId,
            String objectType,
            String title,
            String text,
            String prompt,
            Long assetId,
            BigDecimal x,
            BigDecimal y,
            BigDecimal width,
            BigDecimal height,
            long version,
            boolean deleted) {
    }
}
