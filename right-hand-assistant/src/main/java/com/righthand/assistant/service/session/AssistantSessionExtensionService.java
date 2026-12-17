package com.righthand.assistant.service.session;

import com.righthand.assistant.entity.run.AssistantRunEntity;
import com.righthand.assistant.entity.run.AssistantToolCallEntity;
import com.righthand.assistant.entity.session.AssistantSessionEntity;
import com.righthand.assistant.entity.session.AssistantSessionEventEntity;
import com.righthand.assistant.repository.memory.AssistantMemoryRepository;
import com.righthand.assistant.repository.run.AssistantRunRepository;
import com.righthand.assistant.repository.run.AssistantToolCallRepository;
import com.righthand.assistant.repository.session.AssistantMessageRepository;
import com.righthand.assistant.repository.session.AssistantSessionEventRepository;
import com.righthand.assistant.repository.session.AssistantSessionRepository;
import com.righthand.assistant.service.governance.AssistantSandboxSessionCleaner;
import com.righthand.billing.service.account.BillingService;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.realtime.service.ticket.RealtimeTicket;
import com.righthand.realtime.service.ticket.RealtimeTicketService;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

@Service
public class AssistantSessionExtensionService {
    private static final List<String> ACTIVE_RUN_STATUSES =
            List.of("RUNNING", "WAITING_APPROVAL", "PAUSED", "WAITING_INPUT");
    private static final List<String> TERMINAL_RUN_STATUSES = List.of("SUCCEEDED", "FAILED", "CANCELLED");
    private static final String REASONING_EVENT = "REASONING";
    private static final String CONTEXT_REFRESHED_EVENT = "CONTEXT_REFRESHED";
    private static final String BILLING_BIZ_TYPE = "ASSISTANT_RUN";
    private static final String TICKET_CHANNEL_PREFIX = "assistant-session:";

    private final AssistantAccessService access;
    private final AssistantSessionRepository sessionRepository;
    private final AssistantSessionEventRepository eventRepository;
    private final AssistantMessageRepository messageRepository;
    private final AssistantMemoryRepository memoryRepository;
    private final AssistantRunRepository runRepository;
    private final AssistantToolCallRepository toolCallRepository;
    private final RealtimeTicketService realtimeTicketService;
    private final BillingService billingService;
    private final AssistantSandboxSessionCleaner sandboxSessionCleaner;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public AssistantSessionExtensionService(
            AssistantAccessService access,
            AssistantSessionRepository sessionRepository,
            AssistantSessionEventRepository eventRepository,
            AssistantMessageRepository messageRepository,
            AssistantMemoryRepository memoryRepository,
            AssistantRunRepository runRepository,
            AssistantToolCallRepository toolCallRepository,
            RealtimeTicketService realtimeTicketService,
            BillingService billingService,
            AssistantSandboxSessionCleaner sandboxSessionCleaner,
            ObjectMapper objectMapper,
            Clock clock) {
        this.access = access;
        this.sessionRepository = sessionRepository;
        this.eventRepository = eventRepository;
        this.messageRepository = messageRepository;
        this.memoryRepository = memoryRepository;
        this.runRepository = runRepository;
        this.toolCallRepository = toolCallRepository;
        this.realtimeTicketService = realtimeTicketService;
        this.billingService = billingService;
        this.sandboxSessionCleaner = sandboxSessionCleaner;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public CapabilitiesView capabilities() {
        return new CapabilitiesView(
                "assistant-v2",
                List.of(
                        "session-delete",
                        "realtime-ticket",
                        "reasoning-history",
                        "context-refresh",
                        "planning-quote",
                        "operation-quote",
                        "operation-approval",
                        "budget-policy",
                        "input-request",
                        "artifact",
                        "source-import",
                        "command-recovery",
                        "skill-directory",
                        "mgt"),
                List.of("http", "sse"),
                true);
    }

    @Transactional
    public void deleteSession(long sessionId, LocalPrincipal actor) {
        AssistantSessionEntity session = access.requireSessionForUpdate(sessionId, actor);
        if (runRepository.existsBySessionIdAndStatusIn(sessionId, ACTIVE_RUN_STATUSES)) {
            throw new ConflictException(
                    "ASSISTANT_SESSION_HAS_ACTIVE_RUN",
                    "The assistant session still has an active run and cannot be deleted.");
        }
        Instant now = clock.instant();
        session.markDeleted(now);
        sessionRepository.save(session);
        access.recordEvent(session, null, "SESSION_DELETED", Map.of("sessionId", sessionId));
    }

    @Transactional(readOnly = true)
    public RealtimeTicketView issueRealtimeTicket(long sessionId, LocalPrincipal actor) {
        access.requireSession(sessionId, actor);
        RealtimeTicket ticket = realtimeTicketService.issue(TICKET_CHANNEL_PREFIX + sessionId);
        return new RealtimeTicketView(ticket.ticket(), ticket.channel(), ticket.expiresAt());
    }

    @Transactional
    public ReasoningView appendReasoning(
            long sessionId, String kind, String content, Long runId, LocalPrincipal actor) {
        AssistantSessionEntity session = access.requireSession(sessionId, actor);
        String normalizedContent = validateContent(content);
        String normalizedKind = normalizeReasoningKind(kind);
        if (runId != null) {
            runRepository.findByIdAndSessionId(runId, sessionId)
                    .orElseThrow(() -> new NotFoundException(
                            "ASSISTANT_RUN_NOT_FOUND", "Assistant run was not found."));
        }
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("kind", normalizedKind);
        payload.put("content", normalizedContent);
        AssistantSessionEventEntity event =
                access.recordEvent(session, runId, REASONING_EVENT, payload);
        return new ReasoningView(
                event.getId(), sessionId, runId, normalizedKind, normalizedContent, event.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public PageResult<ReasoningView> listReasoning(
            long sessionId, int page, int size, LocalPrincipal actor) {
        access.requireSession(sessionId, actor);
        AssistantAccessService.validatePage(page, size);
        Page<AssistantSessionEventEntity> events = eventRepository
                .findBySessionIdAndEventTypeOrderByIdDesc(
                        sessionId, REASONING_EVENT, PageRequest.of(page, size));
        List<ReasoningView> items = events.getContent().stream()
                .map(event -> {
                    JsonNode payload = access.readJson(event.getPayloadJson());
                    return new ReasoningView(
                            event.getId(),
                            event.getSessionId(),
                            event.getRunId(),
                            textField(payload, "kind"),
                            textField(payload, "content"),
                            event.getCreatedAt());
                })
                .toList();
        return new PageResult<>(items, page, size, events.getTotalElements());
    }

    @Transactional
    public ContextRefreshView refreshContext(long sessionId, LocalPrincipal actor) {
        AssistantSessionEntity session = access.requireSession(sessionId, actor);
        long messageCount = messageRepository.countBySessionId(sessionId);
        Long maxSeq = messageRepository.findMaxSeq(sessionId);
        long lastMessageSeq = maxSeq == null ? 0L : maxSeq;
        long memoryCount = memoryRepository.countByOwnerUserId(session.getOwnerUserId());
        long runCount = runRepository.countBySessionId(sessionId);
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("messageCount", messageCount);
        payload.put("lastMessageSeq", lastMessageSeq);
        payload.put("memoryCount", memoryCount);
        payload.put("runCount", runCount);
        AssistantSessionEventEntity event =
                access.recordEvent(session, null, CONTEXT_REFRESHED_EVENT, payload);
        session.touch(event.getCreatedAt());
        sessionRepository.save(session);
        return new ContextRefreshView(
                event.getId(),
                sessionId,
                messageCount,
                lastMessageSeq,
                memoryCount,
                runCount,
                event.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public PageResult<SessionEventView> listEvents(
            long sessionId, int page, int size, String eventType, LocalPrincipal actor) {
        access.requireSession(sessionId, actor);
        AssistantAccessService.validatePage(page, size);
        Page<AssistantSessionEventEntity> events;
        if (StringUtils.hasText(eventType)) {
            String normalizedType = eventType.trim().toUpperCase(Locale.ROOT);
            if (normalizedType.length() > 48) {
                throw new ValidationException("INVALID_EVENT_TYPE", "eventType must not exceed 48 characters.");
            }
            events = eventRepository.findBySessionIdAndEventTypeOrderByIdDesc(
                    sessionId, normalizedType, PageRequest.of(page, size));
        } else {
            events = eventRepository.findBySessionIdOrderByIdDesc(sessionId, PageRequest.of(page, size));
        }
        List<SessionEventView> items = events.getContent().stream()
                .map(event -> new SessionEventView(
                        event.getId(),
                        event.getSessionId(),
                        event.getRunId(),
                        event.getEventType(),
                        access.readJson(event.getPayloadJson()),
                        event.getCreatedAt()))
                .toList();
        return new PageResult<>(items, page, size, events.getTotalElements());
    }

    @Transactional(readOnly = true)
    public PageResult<RunStepView> listRunSteps(
            long sessionId, long runId, int page, int size, LocalPrincipal actor) {
        access.requireSession(sessionId, actor);
        AssistantAccessService.validatePage(page, size);
        requireRun(sessionId, runId);
        Page<AssistantSessionEventEntity> events =
                eventRepository.findByRunIdOrderByIdAsc(runId, PageRequest.of(page, size));
        List<RunStepView> items = events.getContent().stream()
                .map(event -> new RunStepView(
                        event.getId(),
                        event.getRunId(),
                        event.getEventType(),
                        access.readJson(event.getPayloadJson()),
                        event.getCreatedAt()))
                .toList();
        return new PageResult<>(items, page, size, events.getTotalElements());
    }

    @Transactional
    public RunControlView pauseRun(long sessionId, long runId, LocalPrincipal actor) {
        AssistantSessionEntity session = access.requireSession(sessionId, actor);
        AssistantRunEntity run = requireRun(sessionId, runId);
        if (!"RUNNING".equals(run.getStatus())) {
            throw new ConflictException(
                    "ASSISTANT_RUN_NOT_RUNNING", "Only a running assistant run can be paused.");
        }
        Instant now = clock.instant();
        run.markPaused(now);
        runRepository.save(run);
        access.recordEvent(session, runId, "RUN_PAUSED", Map.of("status", "PAUSED"));
        return toRunControl(run);
    }

    @Transactional
    public RunControlView resumeRun(long sessionId, long runId, LocalPrincipal actor) {
        AssistantSessionEntity session = access.requireSession(sessionId, actor);
        AssistantRunEntity run = requireRun(sessionId, runId);
        if (!"PAUSED".equals(run.getStatus())) {
            throw new ConflictException(
                    "ASSISTANT_RUN_NOT_PAUSED", "Only a paused assistant run can be resumed.");
        }
        Instant now = clock.instant();
        run.markRunning(now);
        runRepository.save(run);
        access.recordEvent(session, runId, "RUN_RESUMED", Map.of("status", "RUNNING"));
        return toRunControl(run);
    }

    @Transactional
    public RunControlView stopRun(long sessionId, long runId, LocalPrincipal actor) {
        AssistantSessionEntity session = access.requireSession(sessionId, actor);
        AssistantRunEntity run = requireRun(sessionId, runId);
        if (TERMINAL_RUN_STATUSES.contains(run.getStatus())) {
            return toRunControl(run);
        }
        Instant now = clock.instant();
        if (run.getUnitCost().signum() > 0 && "FROZEN".equals(run.getBillingStatus())) {
            billingService.refund(
                    run.getOwnerUserId(),
                    runId,
                    run.getBillingTraceId(),
                    run.getUnitCost(),
                    BILLING_BIZ_TYPE);
        }
        run.markCancelled(
                "ASSISTANT_RUN_STOPPED", "Assistant run was stopped.", now);
        runRepository.save(run);
        sandboxSessionCleaner.terminateSessionsAfterRun(run.getId(), run.getOwnerUserId());
        List<AssistantToolCallEntity> openCalls = toolCallRepository.findByRunIdAndStatusIn(
                runId, List.of("PENDING_APPROVAL", "APPROVED"));
        for (AssistantToolCallEntity call : openCalls) {
            call.markCancelled(now);
        }
        toolCallRepository.saveAll(openCalls);
        access.recordEvent(session, runId, "RUN_STOPPED", Map.of("status", "CANCELLED"));
        return toRunControl(run);
    }

    private AssistantRunEntity requireRun(long sessionId, long runId) {
        return runRepository.findByIdAndSessionId(runId, sessionId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_RUN_NOT_FOUND", "Assistant run was not found."));
    }

    private static RunControlView toRunControl(AssistantRunEntity run) {
        return new RunControlView(run.getId(), run.getSessionId(), run.getStatus(), run.getUpdatedAt());
    }

    private static String validateContent(String content) {
        if (!StringUtils.hasText(content) || content.length() > 100_000) {
            throw new ValidationException(
                    "INVALID_REASONING_CONTENT",
                    "Reasoning content must be between 1 and 100000 characters.");
        }
        return content;
    }

    private static String normalizeReasoningKind(String kind) {
        if (!StringUtils.hasText(kind)) {
            return "THINKING";
        }
        String normalized = kind.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() > 32) {
            throw new ValidationException("INVALID_REASONING_KIND", "Reasoning kind must not exceed 32 characters.");
        }
        return normalized;
    }

    private static String textField(JsonNode payload, String field) {
        if (payload == null) {
            return "";
        }
        JsonNode node = payload.get(field);
        return node != null && node.isString() ? node.stringValue() : "";
    }

    public record CapabilitiesView(String version, List<String> features, List<String> transports, boolean realtime) {
    }

    public record RealtimeTicketView(String ticket, String channel, Instant expiresAt) {
    }

    public record ReasoningView(
            long id, long sessionId, Long runId, String kind, String content, Instant createdAt) {
    }

    public record ContextRefreshView(
            long eventId,
            long sessionId,
            long messageCount,
            long lastMessageSeq,
            long memoryCount,
            long runCount,
            Instant refreshedAt) {
    }

    public record SessionEventView(
            long id, long sessionId, Long runId, String eventType, JsonNode payload, Instant createdAt) {
    }

    public record RunStepView(long id, long runId, String eventType, JsonNode payload, Instant createdAt) {
    }

    public record RunControlView(long id, long sessionId, String status, Instant updatedAt) {
    }
}
