package com.righthand.apps.endpoint.realtime;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.realtime.service.hub.RealtimeChannels;
import com.righthand.realtime.service.hub.RealtimeHub;
import com.righthand.realtime.service.hub.RealtimeSignal;
import com.righthand.realtime.service.hub.RealtimeSubscription;
import com.righthand.realtime.service.ticket.RealtimeTicket;
import com.righthand.realtime.service.ticket.RealtimeTicketService;
import com.righthand.realtime.service.events.UserEventFeed;
import com.righthand.realtime.service.events.UserEventService;
import com.righthand.realtime.service.events.UserEventView;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import com.righthand.support.error.ValidationException;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/realtime/events")
public class RealtimeEventCenterController {
    private static final int REPLAY_PAGE_SIZE = 100;

    private final UserEventService userEventService;
    private final RealtimeHub realtimeHub;
    private final RealtimeTicketService ticketService;
    private final IdentityService identityService;
    private final ExecutorService streamExecutor;
    private final Clock clock;
    private final long streamTimeoutMs;
    private final long heartbeatIntervalMs;

    public RealtimeEventCenterController(
            UserEventService userEventService,
            RealtimeHub realtimeHub,
            RealtimeTicketService ticketService,
            IdentityService identityService,
            @Qualifier("realtimeStreamExecutor") ExecutorService streamExecutor,
            Clock clock,
            @Value("${right-hand.realtime.stream-timeout-ms:300000}") long streamTimeoutMs,
            @Value("${right-hand.realtime.event-stream-heartbeat-ms:15000}") long heartbeatIntervalMs) {
        if (streamTimeoutMs < 1) {
            throw new IllegalArgumentException(
                    "right-hand.realtime.stream-timeout-ms must be positive: " + streamTimeoutMs);
        }
        if (heartbeatIntervalMs < 1) {
            throw new IllegalArgumentException(
                    "right-hand.realtime.event-stream-heartbeat-ms must be positive: "
                            + heartbeatIntervalMs);
        }
        this.userEventService = userEventService;
        this.realtimeHub = realtimeHub;
        this.ticketService = ticketService;
        this.identityService = identityService;
        this.streamExecutor = streamExecutor;
        this.clock = clock;
        this.streamTimeoutMs = streamTimeoutMs;
        this.heartbeatIntervalMs = heartbeatIntervalMs;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('realtime:read')")
    public PageResponse<RealtimeUserEventResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Boolean unreadOnly,
            @RequestParam(required = false) String eventType) {
        LocalPrincipal actor = identityService.currentPrincipal();
        return PageResponse.from(
                userEventService.list(actor.id(), page, size, unreadOnly, eventType),
                this::toResponse);
    }

    @GetMapping("/unread-count")
    @PreAuthorize("hasAuthority('realtime:read')")
    public UnreadCountResponse unreadCount() {
        LocalPrincipal actor = identityService.currentPrincipal();
        return new UnreadCountResponse(userEventService.unreadCount(actor.id()));
    }

    @GetMapping("/{eventId}")
    @PreAuthorize("hasAuthority('realtime:read')")
    public RealtimeUserEventResponse get(@PathVariable long eventId) {
        LocalPrincipal actor = identityService.currentPrincipal();
        return toResponse(userEventService.get(eventId, actor.id()));
    }

    @PostMapping("/{eventId}/read")
    @PreAuthorize("hasAuthority('realtime:write')")
    public RealtimeUserEventResponse markRead(@PathVariable long eventId) {
        LocalPrincipal actor = identityService.currentPrincipal();
        return toResponse(userEventService.markRead(eventId, actor.id()));
    }

    @PostMapping("/read-all")
    @PreAuthorize("hasAuthority('realtime:write')")
    public ReadAllResponse markAllRead() {
        LocalPrincipal actor = identityService.currentPrincipal();
        return new ReadAllResponse(userEventService.markAllRead(actor.id()));
    }

    @PostMapping("/ticket")
    @PreAuthorize("hasAuthority('realtime:read')")
    public ResponseEntity<RealtimeTicketResponse> ticket() {
        LocalPrincipal actor = identityService.currentPrincipal();
        RealtimeTicket ticket = ticketService.issue(RealtimeChannels.user(actor.id()));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new RealtimeTicketResponse(
                        ticket.ticket(), ticket.expiresAt(), ticket.channel()));
    }

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAuthority('realtime:read')")
    public SseEmitter stream(
            @RequestParam(defaultValue = "0") long afterSeq,
            @RequestHeader(name = "Last-Event-ID", required = false) String lastEventId) {
        long cursor = resolveCursor(afterSeq, lastEventId);
        LocalPrincipal actor = identityService.currentPrincipal();
        SseEmitter emitter = new SseEmitter(streamTimeoutMs);
        UserEventStream stream = new UserEventStream(emitter, actor.id(), cursor);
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

    private RealtimeUserEventResponse toResponse(UserEventView event) {
        return new RealtimeUserEventResponse(
                event.id(),
                event.seq(),
                event.eventType(),
                event.payload(),
                event.createdAt(),
                event.readAt());
    }

    private final class UserEventStream {
        private final SseEmitter emitter;
        private final long userId;
        private final AtomicLong cursor;
        private final BlockingQueue<Boolean> wakeups = new LinkedBlockingQueue<>(1);
        private final AtomicBoolean closed = new AtomicBoolean();
        private final AtomicBoolean emitterCompleted = new AtomicBoolean();
        private final RealtimeSubscription subscription;
        private Instant nextHeartbeatAt;

        private UserEventStream(SseEmitter emitter, long userId, long cursor) {
            this.emitter = emitter;
            this.userId = userId;
            this.cursor = new AtomicLong(cursor);
            this.subscription = realtimeHub.subscribe(
                    RealtimeChannels.user(userId), this::onSignal);
            this.nextHeartbeatAt = clock.instant().plusMillis(heartbeatIntervalMs);
            emitter.onCompletion(this::handleDisconnect);
            emitter.onError(error -> handleDisconnect());
            emitter.onTimeout(this::handleTimeout);
        }

        private void start() {
            streamExecutor.execute(this::run);
        }

        private void onSignal(RealtimeSignal signal) {
            if (signal.seq() > cursor.get()) {
                wakeups.offer(Boolean.TRUE);
            }
        }

        private void run() {
            try {
                while (!closed.get()) {
                    drain();
                    if (closed.get()) {
                        return;
                    }
                    wakeups.poll(heartbeatIntervalMs, TimeUnit.MILLISECONDS);
                    if (closed.get()) {
                        return;
                    }
                    Instant now = clock.instant();
                    if (!now.isBefore(nextHeartbeatAt)) {
                        sendHeartbeat(now);
                        nextHeartbeatAt = now.plusMillis(heartbeatIntervalMs);
                    }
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

        private void drain() throws IOException {
            boolean hasMore = true;
            while (hasMore && !closed.get()) {
                UserEventFeed feed =
                        userEventService.listAfter(userId, cursor.get(), REPLAY_PAGE_SIZE);
                for (UserEventView event : feed.items()) {
                    if (closed.get()) {
                        return;
                    }
                    sendEvent(event);
                    cursor.set(event.seq());
                }
                hasMore = feed.hasMore();
            }
        }

        private void sendEvent(UserEventView event) throws IOException {
            try {
                emitter.send(SseEmitter.event()
                        .id(Long.toString(event.seq()))
                        .data(toResponse(event), MediaType.APPLICATION_JSON));
            } catch (IllegalStateException exception) {
                throw new IOException("User event stream emitter is closed.", exception);
            }
        }

        private void sendHeartbeat(Instant at) throws IOException {
            try {
                emitter.send(SseEmitter.event()
                        .name("heartbeat")
                        .data(new StreamHeartbeat(at), MediaType.APPLICATION_JSON));
            } catch (IllegalStateException exception) {
                throw new IOException("User event stream emitter is closed.", exception);
            }
        }

        private void handleTimeout() {
            handleDisconnect();
            if (emitterCompleted.compareAndSet(false, true)) {
                emitter.complete();
            }
        }

        private void handleDisconnect() {
            if (closed.compareAndSet(false, true)) {
                subscription.close();
                wakeups.offer(Boolean.TRUE);
            }
        }

        private void handleStreamFailure(RuntimeException exception) {
            if (closed.compareAndSet(false, true)) {
                subscription.close();
                wakeups.offer(Boolean.TRUE);
                if (emitterCompleted.compareAndSet(false, true)) {
                    emitter.completeWithError(exception);
                }
            }
        }
    }

    public record RealtimeUserEventResponse(
            long id,
            long seq,
            String eventType,
            JsonNode payload,
            Instant createdAt,
            Instant readAt) {
    }

    public record UnreadCountResponse(long count) {
    }

    public record ReadAllResponse(int markedCount) {
    }

    public record RealtimeTicketResponse(String ticket, Instant expiresAt, String channel) {
    }

    private record StreamHeartbeat(Instant at) {
    }
}
