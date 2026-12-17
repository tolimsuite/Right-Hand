package com.righthand.assistant.service.run;

import com.righthand.assistant.entity.run.AssistantRunEntity;
import com.righthand.assistant.entity.run.AssistantToolCallEntity;
import com.righthand.assistant.entity.session.AssistantMessageEntity;
import com.righthand.assistant.entity.session.AssistantSessionEntity;
import com.righthand.assistant.entity.session.AssistantSessionEventEntity;
import com.righthand.assistant.repository.run.AssistantRunRepository;
import com.righthand.assistant.repository.run.AssistantToolCallRepository;
import com.righthand.assistant.repository.session.AssistantMessageRepository;
import com.righthand.assistant.repository.session.AssistantSessionEventRepository;
import com.righthand.assistant.repository.session.AssistantSessionRepository;
import com.righthand.assistant.service.budget.AssistantBudgetService;
import com.righthand.assistant.service.governance.AssistantSandboxSessionCleaner;
import com.righthand.assistant.service.session.AssistantMessageView;
import com.righthand.assistant.service.session.AssistantService;
import com.righthand.assistant.service.stream.AssistantStreamBroker;
import com.righthand.assistant.service.stream.AssistantStreamCancellation;
import com.righthand.assistant.service.stream.AssistantStreamDeltaService;
import com.righthand.assistant.service.stream.AssistantStreamDeltaView;
import com.righthand.assistant.service.stream.AssistantStreamSink;
import com.righthand.billing.service.account.BillingService;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.model.service.model.ModelCatalogService;
import com.righthand.model.service.model.TextModelSpec;
import com.righthand.provider.core.text.StreamingTextProviderClient;
import com.righthand.provider.core.text.TextProviderClient;
import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.DomainException;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import com.righthand.support.pagination.PageValidator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

@Service
public class AssistantCompletionService {
    private static final Logger LOG = LoggerFactory.getLogger(AssistantCompletionService.class);
    private static final String USER_ROLE = "USER";
    private static final String ASSISTANT_ROLE = "ASSISTANT";
    private static final String RUNNING_STATUS = "RUNNING";
    private static final String WAITING_APPROVAL_STATUS = "WAITING_APPROVAL";
    private static final String CANCELLED_ERROR_CODE = "ASSISTANT_RUN_CANCELLED";
    private static final String CANCELLED_ERROR_MESSAGE = "Assistant run was cancelled.";
    private static final String STREAM_DISCONNECTED_ERROR_CODE = "ASSISTANT_STREAM_DISCONNECTED";
    private static final String STREAM_DISCONNECTED_ERROR_MESSAGE = "Assistant stream disconnected before completion.";
    private static final String BILLING_BIZ_TYPE = "ASSISTANT_RUN";
    private static final int MAX_MODEL_CODE_LENGTH = 128;
    private static final int MAX_CONTENT_LENGTH = 100_000;
    private static final int MAX_CLIENT_REQUEST_ID_LENGTH = 128;
    private static final int MAX_ERROR_MESSAGE_LENGTH = 500;
    private static final int MAX_CONTEXT_MESSAGES = 50;
    private static final int MAX_CONTEXT_CHARS = 100_000;

    private final AssistantSessionRepository sessionRepository;
    private final AssistantMessageRepository messageRepository;
    private final AssistantRunRepository runRepository;
    private final AssistantToolCallRepository toolCallRepository;
    private final AssistantSessionEventRepository sessionEventRepository;
    private final AssistantBudgetService budgetService;
    private final ModelCatalogService modelCatalogService;
    private final BillingService billingService;
    private final List<TextProviderClient> providerClients;
    private final List<StreamingTextProviderClient> streamingProviderClients;
    private final AssistantStreamDeltaService streamDeltaService;
    private final AssistantStreamBroker streamBroker;
    private final AssistantSandboxSessionCleaner sandboxSessionCleaner;
    private final ConcurrentHashMap<Long, ActiveStream> activeStreams = new ConcurrentHashMap<>();
    private final ExecutorService streamExecutor;
    private final Environment environment;
    private final Clock clock;
    private final TransactionTemplate transactions;

    public AssistantCompletionService(
            AssistantSessionRepository sessionRepository,
            AssistantMessageRepository messageRepository,
            AssistantRunRepository runRepository,
            AssistantToolCallRepository toolCallRepository,
            AssistantSessionEventRepository sessionEventRepository,
            AssistantBudgetService budgetService,
            ModelCatalogService modelCatalogService,
            BillingService billingService,
            List<TextProviderClient> providerClients,
            List<StreamingTextProviderClient> streamingProviderClients,
            AssistantStreamDeltaService streamDeltaService,
            AssistantStreamBroker streamBroker,
            AssistantSandboxSessionCleaner sandboxSessionCleaner,
            @Qualifier("assistantStreamExecutor") ExecutorService streamExecutor,
            Environment environment,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.runRepository = runRepository;
        this.toolCallRepository = toolCallRepository;
        this.sessionEventRepository = sessionEventRepository;
        this.budgetService = budgetService;
        this.modelCatalogService = modelCatalogService;
        this.billingService = billingService;
        this.providerClients = providerClients;
        this.streamingProviderClients = streamingProviderClients;
        this.streamDeltaService = streamDeltaService;
        this.streamBroker = streamBroker;
        this.sandboxSessionCleaner = sandboxSessionCleaner;
        this.streamExecutor = streamExecutor;
        this.environment = environment;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    public AssistantRunView complete(
            long sessionId, String modelCode, String content, String clientRequestId, LocalPrincipal actor) {
        String normalizedModelCode = validateModelCode(modelCode);
        String normalizedContent = validateContent(content);
        String normalizedClientRequestId = validateClientRequestId(clientRequestId);
        PreparedRun prepared = transactions.execute(status -> prepare(
                sessionId, normalizedModelCode, normalizedContent, normalizedClientRequestId, actor));
        if (prepared instanceof ReplayRun replay) {
            return replay.view();
        }
        NewRun newRun = (NewRun) prepared;
        TextProviderResult result;
        try {
            result = invokeProvider(newRun.model(), newRun.messages());
        } catch (RuntimeException exception) {
            return completeWithFailure(newRun.runId(), exception);
        }
        String replyContent = result.content();
        return transactions.execute(status -> completeSuccess(newRun.runId(), replyContent));
    }

    public void stream(
            long sessionId,
            String modelCode,
            String content,
            String clientRequestId,
            LocalPrincipal actor,
            AssistantStreamSink sink) {
        String normalizedModelCode = validateModelCode(modelCode);
        String normalizedContent = validateContent(content);
        String normalizedClientRequestId = validateClientRequestId(clientRequestId);
        PreparedRun prepared = transactions.execute(status -> prepare(
                sessionId, normalizedModelCode, normalizedContent, normalizedClientRequestId, actor));
        if (prepared instanceof ReplayRun replay) {
            streamExecutor.execute(() -> replayStream(replay.view(), sink));
            return;
        }
        NewRun newRun = (NewRun) prepared;
        ActiveStream active = new ActiveStream();
        activeStreams.put(newRun.runId(), active);
        streamExecutor.execute(() -> runStream(newRun, sink, active, actor));
    }

    private void replayStream(AssistantRunView view, AssistantStreamSink sink) {
        try {
            sink.start(view.id(), view.sessionId());
            sink.done(view);
        } finally {
            sink.complete();
        }
    }

    private void runStream(NewRun newRun, AssistantStreamSink sink, ActiveStream active, LocalPrincipal actor) {
        active.worker = Thread.currentThread();
        try {
            sink.start(newRun.runId(), newRun.sessionId());
            if (sink.isClosed()) {
                cancelStreamDisconnected(newRun.sessionId(), newRun.runId(), actor);
                return;
            }
            if (active.cancellation.isCancelled()) {
                sink.done(currentRunView(newRun.sessionId(), newRun.runId()));
                return;
            }
            TextProviderResult result;
            try {
                result = invokeStreamingProvider(newRun, sink, active.cancellation);
            } catch (RuntimeException exception) {
                if (active.cancellation.isCancelled()) {
                    sink.done(currentRunView(newRun.sessionId(), newRun.runId()));
                    return;
                }
                sink.done(completeWithFailure(newRun.runId(), exception));
                return;
            }
            if (active.cancellation.isCancelled()) {
                sink.done(currentRunView(newRun.sessionId(), newRun.runId()));
                return;
            }
            AssistantRunView completed = transactions.execute(
                    status -> completeSuccess(newRun.runId(), result.content()));
            sink.done(completed);
        } catch (RuntimeException exception) {
            LOG.error("Assistant streaming completion aborted runId={}", newRun.runId(), exception);
        } finally {
            activeStreams.remove(newRun.runId(), active);
            sink.complete();
        }
    }

    private AssistantRunView currentRunView(long sessionId, long runId) {
        return transactions.execute(status -> {
            AssistantRunEntity run = runRepository.findByIdAndSessionId(runId, sessionId)
                    .orElseThrow(() -> new IllegalStateException("Assistant run disappeared: " + runId));
            return toRunView(run);
        });
    }

    private AssistantRunView completeWithFailure(long runId, RuntimeException exception) {
        String errorCode = errorCode(exception);
        String errorMessage = safeErrorMessage(exception);
        LOG.warn(
                "Assistant completion failed runId={} errorCode={} errorType={}",
                runId,
                errorCode,
                exception.getClass().getSimpleName());
        return transactions.execute(status -> completeFailure(runId, errorCode, errorMessage));
    }

    @Transactional(readOnly = true)
    public AssistantRunView getRun(long sessionId, long runId, LocalPrincipal actor) {
        AssistantRunEntity run = runRepository.findByIdAndSessionId(runId, sessionId)
                .orElseThrow(() -> new NotFoundException("ASSISTANT_RUN_NOT_FOUND", "Assistant run was not found."));
        if (!actor.isMgt() && run.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "ASSISTANT_SESSION_ACCESS_DENIED", "You do not have access to this assistant session.");
        }
        AssistantSessionEntity session = sessionRepository.findById(sessionId).orElse(null);
        if (session == null || session.isDeleted()) {
            throw new NotFoundException("ASSISTANT_RUN_NOT_FOUND", "Assistant run was not found.");
        }
        return toRunView(run);
    }

    @Transactional(readOnly = true)
    public PageResult<AssistantRunView> listRuns(long sessionId, int page, int size, LocalPrincipal actor) {
        AssistantSessionEntity session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_SESSION_NOT_FOUND", "Assistant session was not found."));
        if (session.isDeleted()) {
            throw new NotFoundException(
                    "ASSISTANT_SESSION_NOT_FOUND", "Assistant session was not found.");
        }
        if (!actor.isMgt() && session.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "ASSISTANT_SESSION_ACCESS_DENIED", "You do not have access to this assistant session.");
        }
        validatePage(page, size);
        Page<AssistantRunEntity> runs = runRepository.findBySessionIdOrderByCreatedAtDescIdDesc(
                sessionId, PageRequest.of(page, size));
        List<AssistantRunView> items = runs.getContent().stream().map(this::toRunView).toList();
        return new PageResult<>(items, page, size, runs.getTotalElements());
    }

    public AssistantRunView cancel(long sessionId, long runId, LocalPrincipal actor) {
        CancelOutcome outcome = transactions.execute(status -> cancelLocked(
                sessionId, runId, actor, CANCELLED_ERROR_CODE, CANCELLED_ERROR_MESSAGE));
        abortActiveStream(runId);
        return outcome.view();
    }

    public AssistantRunView cancelStreamDisconnected(long sessionId, long runId, LocalPrincipal actor) {
        CancelOutcome outcome = transactions.execute(status -> cancelLocked(
                sessionId,
                runId,
                actor,
                STREAM_DISCONNECTED_ERROR_CODE,
                STREAM_DISCONNECTED_ERROR_MESSAGE));
        abortActiveStream(runId);
        return outcome.view();
    }

    private CancelOutcome cancelLocked(
            long sessionId, long runId, LocalPrincipal actor, String errorCode, String errorMessage) {
        AssistantRunEntity run = runRepository.findByIdForUpdate(runId)
                .filter(candidate -> candidate.getSessionId() == sessionId)
                .orElseThrow(() -> new NotFoundException("ASSISTANT_RUN_NOT_FOUND", "Assistant run was not found."));
        if (!actor.isMgt() && run.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "ASSISTANT_SESSION_ACCESS_DENIED", "You do not have access to this assistant session.");
        }
        if (!RUNNING_STATUS.equals(run.getStatus())
                && !WAITING_APPROVAL_STATUS.equals(run.getStatus())) {
            return new CancelOutcome(toRunView(run), false);
        }
        if (run.getUnitCost().signum() > 0) {
            billingService.refund(
                    run.getOwnerUserId(),
                    runId,
                    run.getBillingTraceId(),
                    run.getUnitCost(),
                    BILLING_BIZ_TYPE);
        }
        Instant now = clock.instant();
        run.markCancelled(errorCode, errorMessage, now);
        runRepository.save(run);
        sandboxSessionCleaner.terminateSessionsAfterRun(run.getId(), run.getOwnerUserId());
        List<AssistantToolCallEntity> openCalls = toolCallRepository.findByRunIdAndStatusIn(
                runId, List.of("PENDING_APPROVAL", "APPROVED"));
        for (AssistantToolCallEntity call : openCalls) {
            call.markCancelled(now);
        }
        toolCallRepository.saveAll(openCalls);
        streamBroker.publishAfterCommit(runId);
        return new CancelOutcome(toRunView(run), true);
    }

    private void abortActiveStream(long runId) {
        ActiveStream active = activeStreams.get(runId);
        if (active == null) {
            return;
        }
        active.cancellation.cancel();
        Thread worker = active.worker;
        if (worker != null && worker != Thread.currentThread()) {
            worker.interrupt();
        }
    }

    private PreparedRun prepare(
            long sessionId,
            String modelCode,
            String content,
            String clientRequestId,
            LocalPrincipal actor) {
        AssistantSessionEntity session = sessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_SESSION_NOT_FOUND", "Assistant session was not found."));
        if (session.isDeleted()) {
            throw new NotFoundException(
                    "ASSISTANT_SESSION_NOT_FOUND", "Assistant session was not found.");
        }
        if (!actor.isMgt() && session.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "ASSISTANT_SESSION_ACCESS_DENIED", "You do not have access to this assistant session.");
        }
        long ownerUserId = session.getOwnerUserId();
        Optional<AssistantMessageEntity> existing = messageRepository
                .findByOwnerUserIdAndClientRequestId(ownerUserId, clientRequestId);
        if (existing.isPresent()) {
            return replayOrConflict(existing.get(), sessionId, modelCode, content);
        }
        TextModelSpec model = modelCatalogService.requireTextModel(modelCode);
        BigDecimal unitCost = model.unitCost().setScale(4, RoundingMode.HALF_UP);
        budgetService.assertRunAllowed(sessionId, ownerUserId, unitCost);
        Instant now = clock.instant();
        long nextSeq = messageRepository.findMaxSeq(sessionId) + 1L;
        AssistantMessageEntity userMessage = new AssistantMessageEntity(
                sessionId, ownerUserId, nextSeq, USER_ROLE, content, clientRequestId, now);
        try {
            userMessage = messageRepository.saveAndFlush(userMessage);
        } catch (DataIntegrityViolationException exception) {
            throw new ConflictException(
                    "ASSISTANT_COMPLETION_IDEMPOTENCY_CONFLICT",
                    "The clientRequestId was already used with a different completion request.");
        }
        String traceId = "asst_" + UUID.randomUUID().toString().replace("-", "");
        AssistantRunEntity run = runRepository.saveAndFlush(new AssistantRunEntity(
                sessionId, ownerUserId, userMessage.getId(), model.modelCode(), unitCost, traceId, now));
        sessionEventRepository.save(new AssistantSessionEventEntity(
                sessionId, ownerUserId, run.getId(), "RUN_CREATED", "{\"kind\":\"COMPLETION\"}", now));
        if (unitCost.signum() > 0) {
            billingService.reserve(ownerUserId, run.getId(), traceId, unitCost, BILLING_BIZ_TYPE);
        }
        session.touch(now);
        List<TextProviderMessage> context = contextMessages(sessionId, userMessage.getSeq());
        return new NewRun(run.getId(), sessionId, model, context);
    }

    private PreparedRun replayOrConflict(
            AssistantMessageEntity existing, long sessionId, String modelCode, String content) {
        Optional<AssistantRunEntity> existingRun = runRepository.findByUserMessageId(existing.getId());
        if (existingRun.isEmpty()
                || existingRun.get().getSessionId() != sessionId
                || !existing.getContent().equals(content)
                || !existingRun.get().getModelCode().equals(modelCode)) {
            throw new ConflictException(
                    "ASSISTANT_COMPLETION_IDEMPOTENCY_CONFLICT",
                    "The clientRequestId was already used with a different completion request.");
        }
        return new ReplayRun(toRunView(existingRun.get()));
    }

    private List<TextProviderMessage> contextMessages(long sessionId, long userMessageSeq) {
        List<AssistantMessageEntity> recentMessages = messageRepository
                .findBySessionIdAndSeqLessThanEqualOrderBySeqDesc(
                        sessionId, userMessageSeq, PageRequest.of(0, MAX_CONTEXT_MESSAGES));
        List<TextProviderMessage> selected = new ArrayList<>();
        int totalChars = 0;
        for (AssistantMessageEntity message : recentMessages) {
            int messageChars = message.getContent().length();
            if (!selected.isEmpty() && totalChars + messageChars > MAX_CONTEXT_CHARS) {
                break;
            }
            selected.add(new TextProviderMessage(message.getRole().toLowerCase(Locale.ROOT), message.getContent()));
            totalChars += messageChars;
        }
        Collections.reverse(selected);
        return List.copyOf(selected);
    }

    private TextProviderResult invokeProvider(TextModelSpec model, List<TextProviderMessage> messages) {
        TextProviderClient client = providerClients.stream()
                .filter(candidate -> candidate.protocol().equals(model.protocol()))
                .findFirst()
                .orElseThrow(() -> new TextProviderException(
                        "PROVIDER_NOT_FOUND", "No text provider adapter supports this protocol."));
        TextProviderResult result = client.complete(new TextProviderRequest(
                model.providerCode(),
                model.baseUrl(),
                resolveApiKey(model.apiKeyEnv()),
                model.modelCode(),
                messages));
        return validateProviderResult(result);
    }

    private TextProviderResult invokeStreamingProvider(
            NewRun newRun, AssistantStreamSink sink, AssistantStreamCancellation cancellation) {
        StreamingTextProviderClient client = streamingProviderClients.stream()
                .filter(candidate -> candidate.protocol().equals(newRun.model().protocol()))
                .findFirst()
                .orElseThrow(() -> new TextProviderException(
                        "PROVIDER_NOT_FOUND", "No text provider adapter supports this protocol."));
        TextProviderRequest request = new TextProviderRequest(
                newRun.model().providerCode(),
                newRun.model().baseUrl(),
                resolveApiKey(newRun.model().apiKeyEnv()),
                newRun.model().modelCode(),
                newRun.messages());
        AtomicInteger streamedChars = new AtomicInteger();
        cancellation.throwIfCancelled();
        TextProviderResult result = client.stream(request, delta -> {
            cancellation.throwIfCancelled();
            if (!StringUtils.hasLength(delta)) {
                return;
            }
            if (streamedChars.addAndGet(delta.length()) > MAX_CONTENT_LENGTH) {
                throw new TextProviderException(
                        "PROVIDER_RESPONSE_TOO_LONG", "Text provider response exceeds the allowed length.");
            }
            cancellation.throwIfCancelled();
            AssistantStreamDeltaView persisted = streamDeltaService.appendDelta(newRun.runId(), delta)
                    .orElseThrow(() -> new TextProviderException(
                            "PROVIDER_STREAM_CANCELLED", "Text provider stream was cancelled."));
            sink.delta(newRun.runId(), persisted.delta());
            cancellation.throwIfCancelled();
        }, cancellation);
        cancellation.throwIfCancelled();
        return validateProviderResult(result);
    }

    private static TextProviderResult validateProviderResult(TextProviderResult result) {
        if (result == null || !StringUtils.hasText(result.content())) {
            throw new TextProviderException("PROVIDER_EMPTY_RESULT", "Text provider returned no content.");
        }
        if (result.content().length() > MAX_CONTENT_LENGTH) {
            throw new TextProviderException(
                    "PROVIDER_RESPONSE_TOO_LONG", "Text provider response exceeds the allowed length.");
        }
        return result;
    }

    private AssistantRunView completeSuccess(long runId, String content) {
        AssistantRunEntity run = runRepository.findByIdForUpdate(runId)
                .orElseThrow(() -> new IllegalStateException("Assistant run disappeared: " + runId));
        if (!RUNNING_STATUS.equals(run.getStatus())) {
            return toRunView(run);
        }
        AssistantSessionEntity session = sessionRepository.findByIdForUpdate(run.getSessionId())
                .orElseThrow(() -> new IllegalStateException(
                        "Assistant session disappeared: " + run.getSessionId()));
        Instant now = clock.instant();
        long nextSeq = messageRepository.findMaxSeq(run.getSessionId()) + 1L;
        AssistantMessageEntity assistantMessage = messageRepository.saveAndFlush(new AssistantMessageEntity(
                run.getSessionId(),
                run.getOwnerUserId(),
                nextSeq,
                ASSISTANT_ROLE,
                content,
                "assistant:" + runId + ":" + UUID.randomUUID(),
                now));
        if (run.getUnitCost().signum() > 0) {
            billingService.settle(
                    run.getOwnerUserId(),
                    runId,
                    run.getBillingTraceId(),
                    run.getUnitCost(),
                    run.getUnitCost(),
                    BILLING_BIZ_TYPE);
        }
        run.markSucceeded(assistantMessage.getId(), run.getUnitCost(), now);
        runRepository.save(run);
        sandboxSessionCleaner.terminateSessionsAfterRun(run.getId(), run.getOwnerUserId());
        streamBroker.publishAfterCommit(runId);
        session.touch(now);
        return toRunView(run);
    }

    private AssistantRunView completeFailure(long runId, String errorCode, String errorMessage) {
        AssistantRunEntity run = runRepository.findByIdForUpdate(runId)
                .orElseThrow(() -> new IllegalStateException("Assistant run disappeared: " + runId));
        if (!RUNNING_STATUS.equals(run.getStatus())) {
            return toRunView(run);
        }
        if (run.getUnitCost().signum() > 0) {
            billingService.refund(
                    run.getOwnerUserId(),
                    runId,
                    run.getBillingTraceId(),
                    run.getUnitCost(),
                    BILLING_BIZ_TYPE);
        }
        run.markFailed(errorCode, errorMessage, clock.instant());
        runRepository.save(run);
        sandboxSessionCleaner.terminateSessionsAfterRun(run.getId(), run.getOwnerUserId());
        streamBroker.publishAfterCommit(runId);
        return toRunView(run);
    }

    private String resolveApiKey(String envName) {
        if (!StringUtils.hasText(envName)) {
            return null;
        }
        return environment.getProperty(envName.trim());
    }

    private AssistantRunView toRunView(AssistantRunEntity run) {
        AssistantMessageEntity userMessage = messageRepository.findById(run.getUserMessageId())
                .orElseThrow(() -> new IllegalStateException(
                        "Assistant run user message disappeared: " + run.getUserMessageId()));
        AssistantMessageView assistantMessage = run.getAssistantMessageId() == null
                ? null
                : AssistantService.toMessageView(messageRepository.findById(run.getAssistantMessageId())
                        .orElseThrow(() -> new IllegalStateException(
                                "Assistant run reply message disappeared: " + run.getAssistantMessageId())));
        return new AssistantRunView(
                run.getId(),
                run.getSessionId(),
                run.getOwnerUserId(),
                run.getModelCode(),
                run.getStatus(),
                run.getBillingStatus(),
                run.getUnitCost(),
                run.getActualCost(),
                run.getErrorCode(),
                run.getErrorMessage(),
                run.getCreatedAt(),
                run.getUpdatedAt(),
                AssistantService.toMessageView(userMessage),
                assistantMessage);
    }

    private static String validateModelCode(String modelCode) {
        if (!StringUtils.hasText(modelCode) || modelCode.trim().length() > MAX_MODEL_CODE_LENGTH) {
            throw new ValidationException(
                    "INVALID_MODEL_CODE", "modelCode is required and must not exceed 128 characters.");
        }
        return modelCode.trim();
    }

    private static String validateContent(String content) {
        if (!StringUtils.hasText(content) || content.length() > MAX_CONTENT_LENGTH) {
            throw new ValidationException(
                    "INVALID_MESSAGE_CONTENT", "Message content must be between 1 and 100000 characters.");
        }
        return content;
    }

    private static String validateClientRequestId(String clientRequestId) {
        if (!StringUtils.hasText(clientRequestId)
                || clientRequestId.trim().length() > MAX_CLIENT_REQUEST_ID_LENGTH) {
            throw new ValidationException(
                    "INVALID_CLIENT_REQUEST_ID", "clientRequestId must be between 1 and 128 characters.");
        }
        return clientRequestId.trim();
    }

    private static void validatePage(int page, int size) {
        PageValidator.validate(page, size);
    }

    private static String errorCode(RuntimeException exception) {
        if (exception instanceof TextProviderException providerException) {
            return providerException.code();
        }
        if (exception instanceof DomainException domainException) {
            return domainException.code();
        }
        return "ASSISTANT_COMPLETION_FAILED";
    }

    private static String safeErrorMessage(RuntimeException exception) {
        if (exception instanceof TextProviderException || exception instanceof DomainException) {
            String message = exception.getMessage();
            if (StringUtils.hasText(message)) {
                return message.length() > MAX_ERROR_MESSAGE_LENGTH
                        ? message.substring(0, MAX_ERROR_MESSAGE_LENGTH)
                        : message;
            }
        }
        return "Assistant completion failed.";
    }

    private sealed interface PreparedRun permits ReplayRun, NewRun {
    }

    private record ReplayRun(AssistantRunView view) implements PreparedRun {
    }

    private record NewRun(long runId, long sessionId, TextModelSpec model, List<TextProviderMessage> messages)
            implements PreparedRun {
    }

    private record CancelOutcome(AssistantRunView view, boolean cancelled) {
    }

    private static final class ActiveStream {
        private final AssistantStreamCancellation cancellation = new AssistantStreamCancellation();
        private volatile Thread worker;
    }
}
