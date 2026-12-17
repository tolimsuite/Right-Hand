package com.righthand.apps.endpoint.assistant.session;

import com.righthand.assistant.service.run.AssistantCompletionService;
import com.righthand.assistant.service.run.AgentRunView;
import com.righthand.assistant.service.run.AgentToolCallView;
import com.righthand.assistant.service.run.AssistantAgentService;
import com.righthand.assistant.service.session.AssistantMessageFeed;
import com.righthand.assistant.service.session.AssistantMessageView;
import com.righthand.assistant.service.run.AssistantRunRecoveryService;
import com.righthand.assistant.service.run.AssistantRunView;
import com.righthand.assistant.service.session.AssistantService;
import com.righthand.assistant.service.session.AssistantSessionView;
import com.righthand.assistant.service.stream.AssistantStreamBroker;
import com.righthand.assistant.service.stream.AssistantStreamDeltaFeed;
import com.righthand.assistant.service.stream.AssistantStreamDeltaService;
import com.righthand.assistant.service.stream.AssistantStreamDeltaView;
import com.righthand.assistant.service.stream.AssistantStreamSink;
import com.righthand.assistant.service.stream.AssistantStreamSubscription;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import com.righthand.support.error.ValidationException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/assistant/sessions")
public class AssistantController {
    private static final Logger LOG = LoggerFactory.getLogger(AssistantController.class);
    private static final long STREAM_TIMEOUT_MS = 300_000L;
    private static final int REPLAY_PAGE_SIZE = 100;
    private static final long STREAM_REFRESH_INTERVAL_MS = 1_000L;
    private static final long RECOVERY_CHECK_INTERVAL_MS = 5_000L;
    private static final String RUNNING_STATUS = "RUNNING";

    private final AssistantService assistantService;
    private final AssistantCompletionService assistantCompletionService;
    private final AssistantAgentService assistantAgentService;
    private final IdentityService identityService;
    private final AssistantStreamBroker streamBroker;
    private final AssistantStreamDeltaService streamDeltaService;
    private final AssistantRunRecoveryService runRecoveryService;
    private final ExecutorService streamExecutor;

    public AssistantController(
            AssistantService assistantService,
            AssistantCompletionService assistantCompletionService,
            AssistantAgentService assistantAgentService,
            IdentityService identityService,
            AssistantStreamBroker streamBroker,
            AssistantStreamDeltaService streamDeltaService,
            AssistantRunRecoveryService runRecoveryService,
            @Qualifier("assistantStreamExecutor") ExecutorService streamExecutor) {
        this.assistantService = assistantService;
        this.assistantCompletionService = assistantCompletionService;
        this.assistantAgentService = assistantAgentService;
        this.identityService = identityService;
        this.streamBroker = streamBroker;
        this.streamDeltaService = streamDeltaService;
        this.runRecoveryService = runRecoveryService;
        this.streamExecutor = streamExecutor;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('assistant:write')")
    public ResponseEntity<AssistantSessionResponse> create(
            @Valid @RequestBody CreateAssistantSessionRequest request) {
        AssistantSessionView session = assistantService.createSession(
                request.title(), identityService.currentPrincipal());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{sessionId}")
                .buildAndExpand(session.id())
                .toUri();
        return ResponseEntity.created(location).body(toSessionResponse(session));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('assistant:read')")
    public PageResponse<AssistantSessionResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                assistantService.listSessions(identityService.currentPrincipal(), page, size),
                AssistantController::toSessionResponse);
    }

    @GetMapping("/{sessionId}")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantSessionResponse get(@PathVariable long sessionId) {
        return toSessionResponse(assistantService.getSession(sessionId, identityService.currentPrincipal()));
    }

    @PostMapping("/{sessionId}/messages")
    @PreAuthorize("hasAuthority('assistant:write')")
    public ResponseEntity<AssistantMessageResponse> appendMessage(
            @PathVariable long sessionId,
            @Valid @RequestBody AppendAssistantMessageRequest request) {
        AssistantMessageView message = assistantService.appendUserMessage(
                sessionId, request.content(), request.clientRequestId(), identityService.currentPrincipal());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{messageId}")
                .buildAndExpand(message.id())
                .toUri();
        return ResponseEntity.created(location).body(toMessageResponse(message));
    }

    @PostMapping("/{sessionId}/completions")
    @PreAuthorize("hasAuthority('assistant:write')")
    public ResponseEntity<AssistantRunResponse> complete(
            @PathVariable long sessionId,
            @Valid @RequestBody CompleteAssistantRequest request) {
        AssistantRunView run = assistantCompletionService.complete(
                sessionId,
                request.modelCode(),
                request.content(),
                request.clientRequestId(),
                identityService.currentPrincipal());
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_PATH + "/assistant/sessions/{sessionId}/runs/{runId}")
                .buildAndExpand(sessionId, run.id())
                .toUri();
        return ResponseEntity.created(location).body(toRunResponse(run));
    }

    @PostMapping(path = "/{sessionId}/completions/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAuthority('assistant:write')")
    public SseEmitter completeStream(
            @PathVariable long sessionId,
            @Valid @RequestBody CompleteAssistantRequest request) {
        LocalPrincipal actor = identityService.currentPrincipal();
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        AssistantSseSink sink = new AssistantSseSink(emitter, sessionId, actor);
        emitter.onCompletion(sink::handleCompletion);
        emitter.onError(error -> sink.handleError());
        emitter.onTimeout(sink::handleTimeout);
        assistantCompletionService.stream(
                sessionId,
                request.modelCode(),
                request.content(),
                request.clientRequestId(),
                actor,
                sink);
        return emitter;
    }

    @GetMapping("/{sessionId}/runs/{runId}")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AssistantRunResponse getRun(@PathVariable long sessionId, @PathVariable long runId) {
        return toRunResponse(assistantCompletionService.getRun(
                sessionId, runId, identityService.currentPrincipal()));
    }

    @GetMapping(path = "/{sessionId}/runs/{runId}/events/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAuthority('assistant:read')")
    public SseEmitter resumeRunEvents(
            @PathVariable long sessionId,
            @PathVariable long runId,
            @RequestParam(defaultValue = "0") long afterSeq,
            @RequestHeader(name = "Last-Event-ID", required = false) String lastEventId) {
        long cursor = resolveCursor(afterSeq, lastEventId);
        LocalPrincipal actor = identityService.currentPrincipal();
        assistantCompletionService.getRun(sessionId, runId, actor);
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        AssistantRunEventStream stream = new AssistantRunEventStream(emitter, sessionId, runId, cursor, actor);
        stream.start();
        return emitter;
    }

    @GetMapping("/{sessionId}/runs")
    @PreAuthorize("hasAuthority('assistant:read')")
    public PageResponse<AssistantRunResponse> listRuns(
            @PathVariable long sessionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                assistantCompletionService.listRuns(sessionId, page, size, identityService.currentPrincipal()),
                AssistantController::toRunResponse);
    }

    @PostMapping("/{sessionId}/runs/{runId}/cancel")
    @PreAuthorize("hasAuthority('assistant:write')")
    public AssistantRunResponse cancelRun(@PathVariable long sessionId, @PathVariable long runId) {
        return toRunResponse(assistantCompletionService.cancel(
                sessionId, runId, identityService.currentPrincipal()));
    }

    @PostMapping("/{sessionId}/agent-runs")
    @PreAuthorize("hasAuthority('assistant:write')")
    public ResponseEntity<AgentRunResponse> startAgentRun(
            @PathVariable long sessionId,
            @Valid @RequestBody StartAgentRunRequest request) {
        AgentRunView run = assistantAgentService.start(
                sessionId,
                request.modelCode(),
                request.content(),
                request.clientRequestId(),
                request.maxSteps(),
                identityService.currentPrincipal());
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_PATH + "/assistant/sessions/{sessionId}/agent-runs/{runId}")
                .buildAndExpand(sessionId, run.id())
                .toUri();
        return ResponseEntity.created(location).body(toAgentRunResponse(run));
    }

    @GetMapping("/{sessionId}/agent-runs/{runId}")
    @PreAuthorize("hasAuthority('assistant:read')")
    public AgentRunResponse getAgentRun(@PathVariable long sessionId, @PathVariable long runId) {
        return toAgentRunResponse(assistantAgentService.getRun(
                sessionId, runId, identityService.currentPrincipal()));
    }

    @GetMapping("/{sessionId}/agent-runs")
    @PreAuthorize("hasAuthority('assistant:read')")
    public PageResponse<AgentRunResponse> listAgentRuns(
            @PathVariable long sessionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                assistantAgentService.listRuns(sessionId, page, size, identityService.currentPrincipal()),
                AssistantController::toAgentRunResponse);
    }

    @GetMapping("/{sessionId}/messages")
    @PreAuthorize("hasAuthority('assistant:read')")
    public MessageFeedResponse messages(
            @PathVariable long sessionId,
            @RequestParam(defaultValue = "0") long afterSeq,
            @RequestParam(defaultValue = "100") int limit) {
        AssistantMessageFeed feed = assistantService.listMessages(
                sessionId, afterSeq, limit, identityService.currentPrincipal());
        return new MessageFeedResponse(
                feed.items().stream().map(AssistantController::toMessageResponse).toList(),
                feed.lastSeq(),
                feed.hasMore());
    }

    private static AssistantSessionResponse toSessionResponse(AssistantSessionView session) {
        return new AssistantSessionResponse(
                session.id(),
                session.ownerUserId(),
                session.title(),
                session.createdAt(),
                session.updatedAt());
    }

    private static AssistantMessageResponse toMessageResponse(AssistantMessageView message) {
        return new AssistantMessageResponse(
                message.id(),
                message.sessionId(),
                message.ownerUserId(),
                message.seq(),
                message.role(),
                message.content(),
                message.clientRequestId(),
                message.createdAt());
    }

    private static AssistantRunResponse toRunResponse(AssistantRunView run) {
        return new AssistantRunResponse(
                run.id(),
                run.sessionId(),
                run.ownerUserId(),
                run.modelCode(),
                run.status(),
                run.billingStatus(),
                run.unitCost(),
                run.actualCost(),
                run.errorCode(),
                run.errorMessage(),
                run.createdAt(),
                run.updatedAt(),
                toMessageResponse(run.userMessage()),
                run.assistantMessage() == null ? null : toMessageResponse(run.assistantMessage()));
    }

    public static AgentToolCallResponse toAgentToolCallResponse(AgentToolCallView call) {
        return new AgentToolCallResponse(
                call.id(),
                call.runId(),
                call.sessionId(),
                call.ownerUserId(),
                call.iteration(),
                call.toolName(),
                call.arguments(),
                call.status(),
                call.requiresApproval(),
                call.result(),
                call.errorCode(),
                call.errorMessage(),
                call.decidedByUserId(),
                call.decidedAt(),
                call.createdAt(),
                call.updatedAt());
    }

    public static AgentRunResponse toAgentRunResponse(AgentRunView run) {
        return new AgentRunResponse(
                run.id(),
                run.sessionId(),
                run.ownerUserId(),
                run.modelCode(),
                run.kind(),
                run.status(),
                run.billingStatus(),
                run.unitCost(),
                run.actualCost(),
                run.errorCode(),
                run.errorMessage(),
                run.createdAt(),
                run.updatedAt(),
                toMessageResponse(run.userMessage()),
                run.assistantMessage() == null ? null : toMessageResponse(run.assistantMessage()),
                run.plan(),
                run.iterationCount(),
                run.maxSteps(),
                run.toolCalls().stream().map(AssistantController::toAgentToolCallResponse).toList(),
                run.pendingApproval() == null
                        ? null
                        : toAgentToolCallResponse(run.pendingApproval()));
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
                throw new ValidationException("INVALID_LAST_EVENT_ID", "Last-Event-ID must not be negative.");
            }
            return parsed;
        }
        if (afterSeq < 0) {
            throw new ValidationException("INVALID_AFTER_SEQ", "afterSeq must not be negative.");
        }
        return afterSeq;
    }

    private final class AssistantSseSink implements AssistantStreamSink {
        private final SseEmitter emitter;
        private final long sessionId;
        private final LocalPrincipal actor;
        private final AtomicBoolean stopped = new AtomicBoolean();
        private final AtomicBoolean normalCompletion = new AtomicBoolean();
        private final AtomicBoolean doneDelivered = new AtomicBoolean();
        private final AtomicBoolean emitterCompleted = new AtomicBoolean();
        private final AtomicReference<Long> runId = new AtomicReference<>();

        private AssistantSseSink(SseEmitter emitter, long sessionId, LocalPrincipal actor) {
            this.emitter = emitter;
            this.sessionId = sessionId;
            this.actor = actor;
        }

        @Override
        public void start(long runId, long sessionId) {
            this.runId.set(runId);
            if (stopped.get()) {
                return;
            }
            send("start", new CompletionStartEvent(runId, sessionId));
        }

        @Override
        public void delta(long runId, String delta) {
            send("delta", new CompletionDeltaEvent(runId, delta));
        }

        @Override
        public void done(AssistantRunView run) {
            doneDelivered.set(true);
            send("done", toRunResponse(run));
        }

        @Override
        public void complete() {
            normalCompletion.set(true);
            if (stopped.compareAndSet(false, true) && emitterCompleted.compareAndSet(false, true)) {
                emitter.complete();
            }
        }

        @Override
        public boolean isClosed() {
            return stopped.get();
        }

        private void handleCompletion() {
            if (normalCompletion.get() || doneDelivered.get()) {
                return;
            }
            handleDisconnect();
        }

        private void handleError() {
            handleDisconnect();
        }

        private void handleTimeout() {
            handleDisconnect();
            if (emitterCompleted.compareAndSet(false, true)) {
                emitter.complete();
            }
        }

        private void handleDisconnect() {
            if (normalCompletion.get() || doneDelivered.get()) {
                stopped.set(true);
                return;
            }
            if (stopped.compareAndSet(false, true)) {
                Long id = runId.get();
                if (id != null) {
                    assistantCompletionService.cancelStreamDisconnected(sessionId, id, actor);
                }
            }
        }

        private void send(String eventName, Object payload) {
            if (stopped.get()) {
                return;
            }
            try {
                emitter.send(SseEmitter.event().name(eventName).data(payload, MediaType.APPLICATION_JSON));
            } catch (IOException exception) {
                LOG.debug("Assistant completion stream closed before event delivery event={}", eventName, exception);
                handleDisconnect();
            } catch (IllegalStateException exception) {
                LOG.debug("Assistant completion stream is no longer open event={}", eventName, exception);
                handleDisconnect();
            }
        }
    }

    private final class AssistantRunEventStream {
        private final SseEmitter emitter;
        private final long sessionId;
        private final long runId;
        private final LocalPrincipal actor;
        private final BlockingQueue<Boolean> signals = new LinkedBlockingQueue<>(1);
        private final AtomicBoolean closed = new AtomicBoolean();
        private final AtomicBoolean normalCompletion = new AtomicBoolean();
        private final AtomicBoolean emitterCompleted = new AtomicBoolean();
        private final AssistantStreamSubscription subscription;
        private long cursor;
        private long lastRecoveryCheck;

        private AssistantRunEventStream(
                SseEmitter emitter, long sessionId, long runId, long cursor, LocalPrincipal actor) {
            this.emitter = emitter;
            this.sessionId = sessionId;
            this.runId = runId;
            this.cursor = cursor;
            this.actor = actor;
            this.subscription = streamBroker.subscribe(runId, this::signal);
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
                    AssistantRunView run = assistantCompletionService.getRun(sessionId, runId, actor);
                    if (!RUNNING_STATUS.equals(run.status())) {
                        cursor = drain(cursor);
                        if (closed.get()) {
                            return;
                        }
                        send("done", toRunResponse(run));
                        completeNormally();
                        return;
                    }
                    if (recoverIfStale()) {
                        continue;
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
                AssistantStreamDeltaFeed feed = streamDeltaService.listAfter(runId, currentCursor, REPLAY_PAGE_SIZE);
                for (AssistantStreamDeltaView delta : feed.items()) {
                    if (closed.get()) {
                        return currentCursor;
                    }
                    try {
                        emitter.send(SseEmitter.event()
                                .id(Long.toString(delta.seq()))
                                .name("delta")
                                .data(new CompletionDeltaEvent(runId, delta.delta()), MediaType.APPLICATION_JSON));
                    } catch (IllegalStateException exception) {
                        throw new IOException("Assistant stream emitter is closed.", exception);
                    }
                    currentCursor = delta.seq();
                }
                hasMore = feed.hasMore();
            }
            return currentCursor;
        }

        private boolean recoverIfStale() {
            long now = System.currentTimeMillis();
            if (now - lastRecoveryCheck < RECOVERY_CHECK_INTERVAL_MS) {
                return false;
            }
            lastRecoveryCheck = now;
            return runRecoveryService.recoverRun(runId);
        }

        private void send(String eventName, Object payload) throws IOException {
            try {
                emitter.send(SseEmitter.event().name(eventName).data(payload, MediaType.APPLICATION_JSON));
            } catch (IllegalStateException exception) {
                throw new IOException("Assistant stream emitter is closed.", exception);
            }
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
            boolean first = closed.compareAndSet(false, true);
            subscription.close();
            if (first) {
                assistantCompletionService.cancelStreamDisconnected(sessionId, runId, actor);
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

    public record CreateAssistantSessionRequest(@NotBlank @Size(max = 200) String title) {
    }

    public record AppendAssistantMessageRequest(
            @NotBlank @Size(max = 100000) String content,
            @NotBlank @Size(max = 128) String clientRequestId) {
    }

    public record CompleteAssistantRequest(
            @NotBlank @Size(max = 128) String modelCode,
            @NotBlank @Size(max = 100000) String content,
            @NotBlank @Size(max = 128) String clientRequestId) {
    }

    public record StartAgentRunRequest(
            @NotBlank @Size(max = 128) String modelCode,
            @NotBlank @Size(max = 100000) String content,
            @NotBlank @Size(max = 128) String clientRequestId,
            @Min(1) @Max(10) Integer maxSteps) {
    }

    public record AssistantSessionResponse(
            long id,
            long ownerUserId,
            String title,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record AssistantMessageResponse(
            long id,
            long sessionId,
            long ownerUserId,
            long seq,
            String role,
            String content,
            String clientRequestId,
            Instant createdAt) {
    }

    public record MessageFeedResponse(List<AssistantMessageResponse> items, long lastSeq, boolean hasMore) {
    }

    public record CompletionStartEvent(long runId, long sessionId) {
    }

    public record CompletionDeltaEvent(long runId, String delta) {
    }

    public record AssistantRunResponse(
            long id,
            long sessionId,
            long ownerUserId,
            String modelCode,
            String status,
            String billingStatus,
            BigDecimal unitCost,
            BigDecimal actualCost,
            String errorCode,
            String errorMessage,
            Instant createdAt,
            Instant updatedAt,
            AssistantMessageResponse userMessage,
            AssistantMessageResponse assistantMessage) {
    }

    public record AgentToolCallResponse(
            long id,
            long runId,
            long sessionId,
            long ownerUserId,
            int iteration,
            String toolName,
            JsonNode arguments,
            String status,
            boolean requiresApproval,
            JsonNode result,
            String errorCode,
            String errorMessage,
            Long decidedByUserId,
            Instant decidedAt,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record AgentRunResponse(
            long id,
            long sessionId,
            long ownerUserId,
            String modelCode,
            String kind,
            String status,
            String billingStatus,
            BigDecimal unitCost,
            BigDecimal actualCost,
            String errorCode,
            String errorMessage,
            Instant createdAt,
            Instant updatedAt,
            AssistantMessageResponse userMessage,
            AssistantMessageResponse assistantMessage,
            JsonNode plan,
            int iterationCount,
            int maxSteps,
            List<AgentToolCallResponse> toolCalls,
            AgentToolCallResponse pendingApproval) {
    }
}
