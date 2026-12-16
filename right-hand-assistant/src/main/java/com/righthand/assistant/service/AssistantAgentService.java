package com.righthand.assistant.service;

import com.righthand.assistant.infrastructure.persistence.AssistantMemoryEntity;
import com.righthand.assistant.infrastructure.persistence.AssistantMemoryRepository;
import com.righthand.assistant.infrastructure.persistence.AssistantMessageEntity;
import com.righthand.assistant.infrastructure.persistence.AssistantMessageRepository;
import com.righthand.assistant.infrastructure.persistence.AssistantRunEntity;
import com.righthand.assistant.infrastructure.persistence.AssistantRunRepository;
import com.righthand.assistant.infrastructure.persistence.AssistantSessionEntity;
import com.righthand.assistant.infrastructure.persistence.AssistantSessionEventEntity;
import com.righthand.assistant.infrastructure.persistence.AssistantSessionEventRepository;
import com.righthand.assistant.infrastructure.persistence.AssistantSessionRepository;
import com.righthand.assistant.infrastructure.persistence.AssistantToolCallEntity;
import com.righthand.assistant.infrastructure.persistence.AssistantToolCallRepository;
import com.righthand.assistant.tool.AgentTool;
import com.righthand.assistant.tool.AgentToolContext;
import com.righthand.assistant.tool.AgentToolRegistry;
import com.righthand.billing.service.BillingService;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.model.service.ModelCatalogService;
import com.righthand.model.service.TextModelSpec;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class AssistantAgentService {
    private static final Logger LOG = LoggerFactory.getLogger(AssistantAgentService.class);
    private static final String USER_ROLE = "USER";
    private static final String ASSISTANT_ROLE = "ASSISTANT";
    private static final String KIND_AGENT = "AGENT";
    private static final String RUNNING_STATUS = "RUNNING";
    private static final String WAITING_APPROVAL_STATUS = "WAITING_APPROVAL";
    private static final String TOOL_PENDING_APPROVAL = "PENDING_APPROVAL";
    private static final String TOOL_APPROVED = "APPROVED";
    private static final String TOOL_REJECTED = "REJECTED";
    private static final String TOOL_FAILED = "FAILED";
    private static final String BILLING_BIZ_TYPE = "ASSISTANT_RUN";
    private static final String IDEMPOTENCY_CONFLICT_CODE = "ASSISTANT_AGENT_IDEMPOTENCY_CONFLICT";
    private static final String MAX_STEPS_ERROR_CODE = "ASSISTANT_AGENT_MAX_STEPS_EXCEEDED";
    private static final String MAX_STEPS_ERROR_MESSAGE = "Assistant agent run exceeded the maximum number of steps.";
    private static final String INVALID_PLAN_ERROR_CODE = "ASSISTANT_AGENT_INVALID_PLAN";
    private static final String INVALID_PLAN_ERROR_MESSAGE = "The planning model did not return a valid JSON plan.";
    private static final String UNKNOWN_TOOL_ERROR_CODE = "ASSISTANT_AGENT_UNKNOWN_TOOL";
    private static final String TOOL_FAILED_ERROR_CODE = "ASSISTANT_AGENT_TOOL_FAILED";
    private static final String TOOL_FAILED_ERROR_MESSAGE = "Tool execution failed.";
    private static final String INTERRUPTED_ERROR_CODE = "ASSISTANT_AGENT_INTERRUPTED";
    private static final String FAILED_DEFAULT_CODE = "ASSISTANT_AGENT_FAILED";
    private static final String FAILED_DEFAULT_MESSAGE = "Assistant agent run failed.";
    private static final int DEFAULT_MAX_STEPS = 5;
    private static final int MIN_MAX_STEPS = 1;
    private static final int MAX_ALLOWED_STEPS = 10;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_MODEL_CODE_LENGTH = 128;
    private static final int MAX_CONTENT_LENGTH = 100_000;
    private static final int MAX_CLIENT_REQUEST_ID_LENGTH = 128;
    private static final int MAX_ERROR_MESSAGE_LENGTH = 500;
    private static final int MAX_CONTEXT_MESSAGES = 50;
    private static final int MAX_CONTEXT_CHARS = 100_000;
    private static final int MAX_PROMPT_MEMORIES = 10;
    private static final int MAX_PROMPT_MEMORY_CHARS = 4000;
    private static final int MAX_TOOL_ARGUMENT_FEEDBACK_CHARS = 2000;
    private static final int MAX_TOOL_RESULT_FEEDBACK_CHARS = 4000;
    private static final int MAX_LLM_RESPONSE_CHARS = 100_000;

    private final AssistantSessionRepository sessionRepository;
    private final AssistantMessageRepository messageRepository;
    private final AssistantRunRepository runRepository;
    private final AssistantToolCallRepository toolCallRepository;
    private final AssistantSessionEventRepository sessionEventRepository;
    private final AssistantBudgetService budgetService;
    private final AssistantMemoryRepository memoryRepository;
    private final ModelCatalogService modelCatalogService;
    private final BillingService billingService;
    private final AgentToolRegistry toolRegistry;
    private final AssistantSandboxSessionCleaner sandboxSessionCleaner;
    private final List<TextProviderClient> providerClients;
    private final Environment environment;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final TransactionTemplate transactions;
    private final AgentPlanParser planParser;
    private final int maxAttempts;
    private final long retryBackoffMs;

    public AssistantAgentService(
            AssistantSessionRepository sessionRepository,
            AssistantMessageRepository messageRepository,
            AssistantRunRepository runRepository,
            AssistantToolCallRepository toolCallRepository,
            AssistantSessionEventRepository sessionEventRepository,
            AssistantBudgetService budgetService,
            AssistantMemoryRepository memoryRepository,
            ModelCatalogService modelCatalogService,
            BillingService billingService,
            AgentToolRegistry toolRegistry,
            AssistantSandboxSessionCleaner sandboxSessionCleaner,
            List<TextProviderClient> providerClients,
            Environment environment,
            ObjectMapper objectMapper,
            Clock clock,
            PlatformTransactionManager transactionManager,
            @Value("${right-hand.assistant.agent.max-attempts:3}") int maxAttempts,
            @Value("${right-hand.assistant.agent.retry-backoff-ms:1000}") long retryBackoffMs) {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("right-hand.assistant.agent.max-attempts must be at least 1");
        }
        if (retryBackoffMs < 0) {
            throw new IllegalArgumentException("right-hand.assistant.agent.retry-backoff-ms must not be negative");
        }
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.runRepository = runRepository;
        this.toolCallRepository = toolCallRepository;
        this.sessionEventRepository = sessionEventRepository;
        this.budgetService = budgetService;
        this.memoryRepository = memoryRepository;
        this.modelCatalogService = modelCatalogService;
        this.billingService = billingService;
        this.toolRegistry = toolRegistry;
        this.sandboxSessionCleaner = sandboxSessionCleaner;
        this.providerClients = providerClients;
        this.environment = environment;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
        this.planParser = new AgentPlanParser(objectMapper);
        this.maxAttempts = maxAttempts;
        this.retryBackoffMs = retryBackoffMs;
    }

    public AgentRunView start(
            long sessionId,
            String modelCode,
            String content,
            String clientRequestId,
            Integer requestedMaxSteps,
            LocalPrincipal actor) {
        String normalizedModelCode = validateModelCode(modelCode);
        String normalizedContent = validateContent(content);
        String normalizedClientRequestId = validateClientRequestId(clientRequestId);
        int maxSteps = validateMaxSteps(requestedMaxSteps);
        Prepared prepared = transactions.execute(status -> prepareRun(
                sessionId, normalizedModelCode, normalizedContent, normalizedClientRequestId, maxSteps, actor));
        if (prepared instanceof ReplayRun replay) {
            return replay.view();
        }
        return drive(((NewRun) prepared).runId());
    }

    public AgentRunView approve(long toolCallId, LocalPrincipal actor) {
        long runId = transactions.execute(status -> decideToolCall(toolCallId, actor, true));
        try {
            ToolRecordOutcome execution = executeApprovedTool(runId, toolCallId);
            if (execution.stop()) {
                return execution.view();
            }
            return drive(runId);
        } catch (RuntimeException exception) {
            return failRunWithException(runId, exception);
        }
    }

    public AgentRunView reject(long toolCallId, LocalPrincipal actor) {
        long runId = transactions.execute(status -> decideToolCall(toolCallId, actor, false));
        try {
            return drive(runId);
        } catch (RuntimeException exception) {
            return failRunWithException(runId, exception);
        }
    }

    @Transactional(readOnly = true)
    public AgentRunView getRun(long sessionId, long runId, LocalPrincipal actor) {
        AssistantRunEntity run = runRepository.findByIdAndSessionIdAndKind(runId, sessionId, KIND_AGENT)
                .orElseThrow(() -> new NotFoundException("ASSISTANT_RUN_NOT_FOUND", "Assistant run was not found."));
        if (!actor.isAdmin() && run.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "ASSISTANT_SESSION_ACCESS_DENIED", "You do not have access to this assistant session.");
        }
        AssistantSessionEntity session = sessionRepository.findById(sessionId).orElse(null);
        if (session == null || session.isDeleted()) {
            throw new NotFoundException("ASSISTANT_RUN_NOT_FOUND", "Assistant run was not found.");
        }
        return toAgentRunView(run);
    }

    @Transactional(readOnly = true)
    public PageResult<AgentRunView> listRuns(long sessionId, int page, int size, LocalPrincipal actor) {
        AssistantSessionEntity session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_SESSION_NOT_FOUND", "Assistant session was not found."));
        if (session.isDeleted()) {
            throw new NotFoundException(
                    "ASSISTANT_SESSION_NOT_FOUND", "Assistant session was not found.");
        }
        if (!actor.isAdmin() && session.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "ASSISTANT_SESSION_ACCESS_DENIED", "You do not have access to this assistant session.");
        }
        validatePage(page, size);
        Page<AssistantRunEntity> runs = runRepository.findBySessionIdAndKindOrderByCreatedAtDescIdDesc(
                sessionId, KIND_AGENT, PageRequest.of(page, size));
        List<AgentRunView> items = runs.getContent().stream().map(this::toAgentRunView).toList();
        return new PageResult<>(items, page, size, runs.getTotalElements());
    }

    @Transactional(readOnly = true)
    public void requireRunReadable(long runId, LocalPrincipal actor) {
        AssistantRunEntity run = runRepository.findById(runId)
                .filter(candidate -> KIND_AGENT.equals(candidate.getKind()))
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_RUN_NOT_FOUND", "Assistant run was not found."));
        if (!actor.isAdmin() && run.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "ASSISTANT_SESSION_ACCESS_DENIED", "You do not have access to this assistant session.");
        }
        AssistantSessionEntity session = sessionRepository.findById(run.getSessionId()).orElse(null);
        if (session == null || session.isDeleted()) {
            throw new NotFoundException("ASSISTANT_RUN_NOT_FOUND", "Assistant run was not found.");
        }
    }

    @Transactional(readOnly = true)
    public PageResult<AgentToolCallView> listPendingApprovals(int page, int size, LocalPrincipal actor) {
        validatePage(page, size);
        Page<AssistantToolCallEntity> calls = toolCallRepository.findPendingApprovalsForOwner(
                actor.id(), PageRequest.of(page, size));
        List<AgentToolCallView> items = calls.getContent().stream().map(this::toToolCallView).toList();
        return new PageResult<>(items, page, size, calls.getTotalElements());
    }

    private Prepared prepareRun(
            long sessionId,
            String modelCode,
            String content,
            String clientRequestId,
            int maxSteps,
            LocalPrincipal actor) {
        AssistantSessionEntity session = sessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_SESSION_NOT_FOUND", "Assistant session was not found."));
        if (session.isDeleted()) {
            throw new NotFoundException(
                    "ASSISTANT_SESSION_NOT_FOUND", "Assistant session was not found.");
        }
        if (!actor.isAdmin() && session.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "ASSISTANT_SESSION_ACCESS_DENIED", "You do not have access to this assistant session.");
        }
        long ownerUserId = session.getOwnerUserId();
        Optional<AssistantMessageEntity> existing = messageRepository
                .findByOwnerUserIdAndClientRequestId(ownerUserId, clientRequestId);
        if (existing.isPresent()) {
            return replayOrConflict(existing.get(), sessionId, modelCode, content, maxSteps);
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
                    IDEMPOTENCY_CONFLICT_CODE,
                    "The clientRequestId was already used with a different agent run request.");
        }
        String traceId = "asst_" + UUID.randomUUID().toString().replace("-", "");
        AssistantRunEntity run = runRepository.saveAndFlush(AssistantRunEntity.agent(
                sessionId, ownerUserId, userMessage.getId(), model.modelCode(), unitCost, traceId, maxSteps, now));
        sessionEventRepository.save(new AssistantSessionEventEntity(
                sessionId, ownerUserId, run.getId(), "RUN_CREATED", "{\"kind\":\"AGENT\"}", now));
        if (unitCost.signum() > 0) {
            billingService.reserve(ownerUserId, run.getId(), traceId, unitCost, BILLING_BIZ_TYPE);
        }
        session.touch(now);
        return new NewRun(run.getId());
    }

    private Prepared replayOrConflict(
            AssistantMessageEntity existing,
            long sessionId,
            String modelCode,
            String content,
            int maxSteps) {
        Optional<AssistantRunEntity> existingRun = runRepository.findByUserMessageId(existing.getId());
        if (existingRun.isEmpty()
                || !KIND_AGENT.equals(existingRun.get().getKind())
                || existingRun.get().getSessionId() != sessionId
                || !existing.getContent().equals(content)
                || !existingRun.get().getModelCode().equals(modelCode)
                || existingRun.get().getMaxSteps() != maxSteps) {
            throw new ConflictException(
                    IDEMPOTENCY_CONFLICT_CODE,
                    "The clientRequestId was already used with a different agent run request.");
        }
        return new ReplayRun(toAgentRunView(existingRun.get()));
    }

    private AgentRunView drive(long runId) {
        try {
            while (true) {
                IterationStart start = transactions.execute(status -> beginIteration(runId));
                if (start.stop()) {
                    return start.view();
                }
                AgentPlanParser.ParsedPlan plan;
                try {
                    plan = planWithRetry(start.model(), start.messages());
                } catch (RuntimeException exception) {
                    return failRunWithException(runId, exception);
                }
                StepOutcome step = transactions.execute(status -> recordPlanStep(runId, plan));
                if (step.stop()) {
                    return step.view();
                }
                if (step.toolCallId() != null) {
                    ToolRecordOutcome toolOutcome = executeApprovedTool(runId, step.toolCallId());
                    if (toolOutcome.stop()) {
                        return toolOutcome.view();
                    }
                }
            }
        } catch (RuntimeException exception) {
            return failRunWithException(runId, exception);
        }
    }

    private IterationStart beginIteration(long runId) {
        AssistantRunEntity run = runRepository.findByIdForUpdate(runId)
                .orElseThrow(() -> new IllegalStateException("Assistant run disappeared: " + runId));
        Instant now = clock.instant();
        if (!RUNNING_STATUS.equals(run.getStatus())) {
            return IterationStart.stopped(toAgentRunView(run));
        }
        if (run.getIterationCount() >= run.getMaxSteps()) {
            failRunLocked(run, MAX_STEPS_ERROR_CODE, MAX_STEPS_ERROR_MESSAGE, now);
            return IterationStart.stopped(toAgentRunView(run));
        }
        TextModelSpec model = modelCatalogService.requireTextModel(run.getModelCode());
        List<TextProviderMessage> messages = buildPrompt(run);
        run.touch(now);
        runRepository.save(run);
        return IterationStart.proceed(model, messages);
    }

    private List<TextProviderMessage> buildPrompt(AssistantRunEntity run) {
        List<AssistantMemoryEntity> memories = memoryRepository
                .findByOwnerUserIdOrderByCreatedAtDescIdDesc(
                        run.getOwnerUserId(), PageRequest.of(0, MAX_PROMPT_MEMORIES))
                .getContent();
        List<TextProviderMessage> messages = new ArrayList<>();
        messages.add(new TextProviderMessage("system", systemPrompt(run, memories)));
        AssistantMessageEntity userMessage = messageRepository.findById(run.getUserMessageId())
                .orElseThrow(() -> new IllegalStateException(
                        "Assistant run user message disappeared: " + run.getUserMessageId()));
        messages.addAll(contextMessages(run.getSessionId(), userMessage.getSeq()));
        for (AssistantToolCallEntity call : toolCallRepository.findByRunIdOrderByIterationAsc(run.getId())) {
            messages.add(new TextProviderMessage("user", toolFeedback(call)));
        }
        return List.copyOf(messages);
    }

    private String systemPrompt(AssistantRunEntity run, List<AssistantMemoryEntity> memories) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("You are the Right-Hand assistant agent. You work in controlled single-tool steps.\n");
        prompt.append("Reply with exactly one JSON object and no other text or markdown.\n");
        prompt.append("Tool step schema: ")
                .append("{\"plan\":[\"short step description\"],\"type\":\"tool\",")
                .append("\"tool\":\"<tool name>\",\"arguments\":{...}}\n");
        prompt.append("Final step schema: ")
                .append("{\"plan\":[\"short step description\"],\"type\":\"final\",")
                .append("\"content\":\"final answer\"}\n");
        prompt.append("Call at most one tool per step. You may use at most ")
                .append(run.getMaxSteps())
                .append(" steps; every response uses one step.\n");
        prompt.append("Available tools:\n");
        for (AgentTool tool : toolRegistry.all()) {
            prompt.append("- ").append(tool.name()).append(": ").append(tool.description());
            if (tool.requiresApproval()) {
                prompt.append(" Requires user approval before execution.");
            }
            prompt.append('\n');
        }
        prompt.append("Tool feedback messages contain results, errors, and rejections from earlier steps ")
                .append("in this run. Use them to choose the next step and do not repeat a tool call that succeeded.\n");
        StringBuilder memorySection = new StringBuilder();
        int memoryChars = 0;
        for (AssistantMemoryEntity memory : memories) {
            String content = memory.getContent();
            if (memoryChars + content.length() > MAX_PROMPT_MEMORY_CHARS) {
                break;
            }
            memorySection.append("- ").append(content).append('\n');
            memoryChars += content.length();
        }
        if (!memorySection.isEmpty()) {
            prompt.append("Stored memories for the user (most recent first):\n").append(memorySection);
        }
        return prompt.toString();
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
            selected.add(new TextProviderMessage(
                    message.getRole().toLowerCase(Locale.ROOT), message.getContent()));
            totalChars += messageChars;
        }
        Collections.reverse(selected);
        return List.copyOf(selected);
    }

    private String toolFeedback(AssistantToolCallEntity call) {
        StringBuilder feedback = new StringBuilder("Tool feedback:");
        feedback.append(" iteration=").append(call.getIteration())
                .append(" tool=").append(call.getToolName())
                .append(" status=").append(call.getStatus())
                .append(" arguments=")
                .append(limited(call.getArgumentsJson(), MAX_TOOL_ARGUMENT_FEEDBACK_CHARS));
        if (call.getResultJson() != null) {
            feedback.append(" result=")
                    .append(limited(call.getResultJson(), MAX_TOOL_RESULT_FEEDBACK_CHARS));
        }
        if (call.getErrorCode() != null) {
            feedback.append(" errorCode=").append(call.getErrorCode());
        }
        if (call.getErrorMessage() != null) {
            feedback.append(" errorMessage=").append(call.getErrorMessage());
        }
        if (TOOL_REJECTED.equals(call.getStatus())) {
            feedback.append(" The user rejected this tool call; do not retry it unless the user asks.");
        }
        return feedback.toString();
    }

    private AgentPlanParser.ParsedPlan planWithRetry(
            TextModelSpec model, List<TextProviderMessage> baseMessages) {
        List<TextProviderMessage> messages = new ArrayList<>(baseMessages);
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            TextProviderResult result;
            try {
                result = invokeProvider(model, messages);
            } catch (TextProviderException exception) {
                if (exception.retryable() && attempt < maxAttempts) {
                    waitBeforeRetry();
                    continue;
                }
                throw exception;
            }
            AgentPlanParser.PlanParse parse = planParser.parse(result.content());
            if (parse instanceof AgentPlanParser.ParsedPlan plan) {
                return plan;
            }
            AgentPlanParser.InvalidPlan invalid = (AgentPlanParser.InvalidPlan) parse;
            if (attempt < maxAttempts) {
                messages.add(new TextProviderMessage(
                        "user",
                        "Your previous response was not a valid plan (" + invalid.detail()
                                + "). Reply with exactly one JSON object matching the required schema."));
                waitBeforeRetry();
                continue;
            }
            throw new TextProviderException(INVALID_PLAN_ERROR_CODE, INVALID_PLAN_ERROR_MESSAGE);
        }
        throw new IllegalStateException("Assistant agent planning attempts were exhausted: " + maxAttempts);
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
        if (result == null || result.content() == null) {
            throw new TextProviderException("PROVIDER_EMPTY_RESULT", "Text provider returned no content.");
        }
        if (result.content().length() > MAX_LLM_RESPONSE_CHARS) {
            throw new TextProviderException(
                    "PROVIDER_RESPONSE_TOO_LONG", "Text provider response exceeds the allowed length.");
        }
        return result;
    }

    private void waitBeforeRetry() {
        if (retryBackoffMs == 0) {
            return;
        }
        try {
            Thread.sleep(retryBackoffMs);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new TextProviderException(
                    INTERRUPTED_ERROR_CODE, "Assistant agent retry was interrupted.", exception);
        }
    }

    private StepOutcome recordPlanStep(long runId, AgentPlanParser.ParsedPlan plan) {
        AssistantRunEntity run = runRepository.findByIdForUpdate(runId)
                .orElseThrow(() -> new IllegalStateException("Assistant run disappeared: " + runId));
        if (!RUNNING_STATUS.equals(run.getStatus())) {
            return StepOutcome.stopped(toAgentRunView(run));
        }
        Instant now = clock.instant();
        int nextIteration = run.getIterationCount() + 1;
        if (nextIteration > run.getMaxSteps()) {
            failRunLocked(run, MAX_STEPS_ERROR_CODE, MAX_STEPS_ERROR_MESSAGE, now);
            return StepOutcome.stopped(toAgentRunView(run));
        }
        if ("final".equals(plan.type())) {
            return completeRunWithFinal(run, plan, nextIteration, now);
        }
        return recordToolStep(run, plan, nextIteration, now);
    }

    private StepOutcome completeRunWithFinal(
            AssistantRunEntity run, AgentPlanParser.ParsedPlan plan, int nextIteration, Instant now) {
        AssistantSessionEntity session = sessionRepository.findByIdForUpdate(run.getSessionId())
                .orElseThrow(() -> new IllegalStateException(
                        "Assistant session disappeared: " + run.getSessionId()));
        long nextSeq = messageRepository.findMaxSeq(run.getSessionId()) + 1L;
        AssistantMessageEntity assistantMessage = messageRepository.saveAndFlush(new AssistantMessageEntity(
                run.getSessionId(),
                run.getOwnerUserId(),
                nextSeq,
                ASSISTANT_ROLE,
                plan.content(),
                "assistant:" + run.getId() + ":" + UUID.randomUUID(),
                now));
        run.recordPlan(plan.json(), nextIteration, now);
        if (run.getUnitCost().signum() > 0) {
            billingService.settle(
                    run.getOwnerUserId(),
                    run.getId(),
                    run.getBillingTraceId(),
                    run.getUnitCost(),
                    run.getUnitCost(),
                    BILLING_BIZ_TYPE);
        }
        run.markSucceeded(assistantMessage.getId(), run.getUnitCost(), now);
        runRepository.save(run);
        sandboxSessionCleaner.terminateSessionsAfterRun(run.getId(), run.getOwnerUserId());
        session.touch(now);
        return StepOutcome.stopped(toAgentRunView(run));
    }

    private StepOutcome recordToolStep(
            AssistantRunEntity run, AgentPlanParser.ParsedPlan plan, int nextIteration, Instant now) {
        Optional<AgentTool> registered = toolRegistry.find(plan.toolName());
        if (registered.isEmpty()) {
            AssistantToolCallEntity call = new AssistantToolCallEntity(
                    run.getId(),
                    run.getSessionId(),
                    run.getOwnerUserId(),
                    nextIteration,
                    plan.toolName(),
                    plan.argumentsJson(),
                    TOOL_FAILED,
                    false,
                    now);
            call.markFailed(
                    UNKNOWN_TOOL_ERROR_CODE,
                    limited("Unknown tool: " + plan.toolName() + ".", MAX_ERROR_MESSAGE_LENGTH),
                    now);
            toolCallRepository.saveAndFlush(call);
            run.recordPlan(plan.json(), nextIteration, now);
            runRepository.save(run);
            return StepOutcome.continueLoop();
        }
        AgentTool tool = registered.get();
        boolean requiresApproval = tool.requiresApproval();
        String validationCode = null;
        String validationMessage = null;
        try {
            tool.validate(plan.arguments());
        } catch (DomainException exception) {
            validationCode = exception.code();
            validationMessage = safeErrorMessage(exception);
        }
        if (validationCode != null) {
            AssistantToolCallEntity call = new AssistantToolCallEntity(
                    run.getId(),
                    run.getSessionId(),
                    run.getOwnerUserId(),
                    nextIteration,
                    tool.name(),
                    plan.argumentsJson(),
                    TOOL_FAILED,
                    requiresApproval,
                    now);
            call.markFailed(validationCode, validationMessage, now);
            toolCallRepository.saveAndFlush(call);
            run.recordPlan(plan.json(), nextIteration, now);
            runRepository.save(run);
            return StepOutcome.continueLoop();
        }
        AssistantToolCallEntity call = toolCallRepository.saveAndFlush(new AssistantToolCallEntity(
                run.getId(),
                run.getSessionId(),
                run.getOwnerUserId(),
                nextIteration,
                tool.name(),
                plan.argumentsJson(),
                requiresApproval ? TOOL_PENDING_APPROVAL : TOOL_APPROVED,
                requiresApproval,
                now));
        run.recordPlan(plan.json(), nextIteration, now);
        if (requiresApproval) {
            run.markWaitingApproval(now);
            runRepository.save(run);
            return StepOutcome.stopped(toAgentRunView(run));
        }
        runRepository.save(run);
        return StepOutcome.executeTool(call.getId());
    }

    private Long decideToolCall(long toolCallId, LocalPrincipal actor, boolean approve) {
        long runId = toolCallRepository.findRunIdById(toolCallId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_TOOL_CALL_NOT_FOUND", "Assistant tool call was not found."));
        AssistantRunEntity run = runRepository.findByIdForUpdate(runId)
                .orElseThrow(() -> new IllegalStateException("Assistant run disappeared: " + runId));
        AssistantToolCallEntity call = toolCallRepository.findByIdForUpdate(toolCallId)
                .orElseThrow(() -> new IllegalStateException(
                        "Assistant tool call disappeared: " + toolCallId));
        if (!actor.isAdmin() && call.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "ASSISTANT_APPROVAL_ACCESS_DENIED",
                    "You do not have access to this assistant tool call.");
        }
        if (!TOOL_PENDING_APPROVAL.equals(call.getStatus())) {
            throw new ConflictException(
                    "ASSISTANT_APPROVAL_ALREADY_DECIDED",
                    "The assistant tool call has already been decided.");
        }
        if (!WAITING_APPROVAL_STATUS.equals(run.getStatus())) {
            throw new ConflictException(
                    "ASSISTANT_RUN_NOT_WAITING_APPROVAL",
                    "The assistant run is not waiting for approval.");
        }
        Instant now = clock.instant();
        if (approve) {
            call.markApproved(actor.id(), now);
        } else {
            call.markRejected(actor.id(), now);
        }
        run.markRunning(now);
        toolCallRepository.save(call);
        runRepository.save(run);
        return run.getId();
    }

    private ToolRecordOutcome executeApprovedTool(long runId, long toolCallId) {
        ToolExecutionClaim claim = transactions.execute(status -> claimToolExecution(runId, toolCallId));
        if (claim.stop()) {
            return new ToolRecordOutcome(true, claim.view());
        }
        ToolExecutionOutcome outcome;
        try {
            AgentTool tool = toolRegistry.find(claim.toolName())
                    .orElseThrow(() -> new IllegalStateException(
                            "Assistant tool disappeared: " + claim.toolName()));
            JsonNode result = tool.execute(
                    new AgentToolContext(runId, toolCallId, claim.ownerUserId()), claim.arguments());
            outcome = new ToolExecutionOutcome(true, objectMapper.writeValueAsString(result), null, null);
        } catch (DomainException exception) {
            outcome = new ToolExecutionOutcome(
                    false, null, exception.code(), safeErrorMessage(exception));
        } catch (RuntimeException exception) {
            LOG.warn(
                    "Assistant tool execution failed runId={} toolCallId={} tool={}",
                    runId,
                    toolCallId,
                    claim.toolName(),
                    exception);
            outcome = new ToolExecutionOutcome(
                    false, null, TOOL_FAILED_ERROR_CODE, TOOL_FAILED_ERROR_MESSAGE);
        }
        ToolExecutionOutcome recordedOutcome = outcome;
        return transactions.execute(status -> recordToolOutcome(runId, toolCallId, recordedOutcome));
    }

    private ToolExecutionClaim claimToolExecution(long runId, long toolCallId) {
        AssistantRunEntity run = runRepository.findByIdForUpdate(runId)
                .orElseThrow(() -> new IllegalStateException("Assistant run disappeared: " + runId));
        AssistantToolCallEntity call = toolCallRepository.findByIdForUpdate(toolCallId)
                .orElseThrow(() -> new IllegalStateException(
                        "Assistant tool call disappeared: " + toolCallId));
        if (!RUNNING_STATUS.equals(run.getStatus()) || !TOOL_APPROVED.equals(call.getStatus())) {
            return new ToolExecutionClaim(true, toAgentRunView(run), null, null, null, 0);
        }
        return new ToolExecutionClaim(
                false,
                null,
                call.getId(),
                call.getToolName(),
                readStoredJson(call.getArgumentsJson()),
                call.getOwnerUserId());
    }

    private ToolRecordOutcome recordToolOutcome(
            long runId, long toolCallId, ToolExecutionOutcome outcome) {
        AssistantRunEntity run = runRepository.findByIdForUpdate(runId)
                .orElseThrow(() -> new IllegalStateException("Assistant run disappeared: " + runId));
        AssistantToolCallEntity call = toolCallRepository.findByIdForUpdate(toolCallId)
                .orElseThrow(() -> new IllegalStateException(
                        "Assistant tool call disappeared: " + toolCallId));
        Instant now = clock.instant();
        if (TOOL_APPROVED.equals(call.getStatus())) {
            if (outcome.success()) {
                call.markSucceeded(outcome.resultJson(), now);
            } else {
                call.markFailed(outcome.errorCode(), outcome.errorMessage(), now);
            }
            toolCallRepository.save(call);
        }
        if (!RUNNING_STATUS.equals(run.getStatus())) {
            return new ToolRecordOutcome(true, toAgentRunView(run));
        }
        run.touch(now);
        runRepository.save(run);
        return new ToolRecordOutcome(false, null);
    }

    private AgentRunView failRunWithException(long runId, RuntimeException exception) {
        String errorCode = errorCode(exception);
        String errorMessage = safeErrorMessage(exception);
        LOG.warn(
                "Assistant agent run failed runId={} errorCode={} errorType={}",
                runId,
                errorCode,
                exception.getClass().getSimpleName());
        return transactions.execute(status -> failRun(runId, errorCode, errorMessage));
    }

    private AgentRunView failRun(long runId, String errorCode, String errorMessage) {
        AssistantRunEntity run = runRepository.findByIdForUpdate(runId)
                .orElseThrow(() -> new IllegalStateException("Assistant run disappeared: " + runId));
        if (!RUNNING_STATUS.equals(run.getStatus())) {
            return toAgentRunView(run);
        }
        failRunLocked(run, errorCode, errorMessage, clock.instant());
        return toAgentRunView(run);
    }

    private void failRunLocked(
            AssistantRunEntity run, String errorCode, String errorMessage, Instant now) {
        if (run.getUnitCost().signum() > 0) {
            billingService.refund(
                    run.getOwnerUserId(),
                    run.getId(),
                    run.getBillingTraceId(),
                    run.getUnitCost(),
                    BILLING_BIZ_TYPE);
        }
        run.markFailed(errorCode, errorMessage, now);
        runRepository.save(run);
        sandboxSessionCleaner.terminateSessionsAfterRun(run.getId(), run.getOwnerUserId());
    }

    private AgentRunView toAgentRunView(AssistantRunEntity run) {
        AssistantMessageEntity userMessage = messageRepository.findById(run.getUserMessageId())
                .orElseThrow(() -> new IllegalStateException(
                        "Assistant run user message disappeared: " + run.getUserMessageId()));
        AssistantMessageView assistantMessage = run.getAssistantMessageId() == null
                ? null
                : AssistantService.toMessageView(messageRepository.findById(run.getAssistantMessageId())
                        .orElseThrow(() -> new IllegalStateException(
                                "Assistant run reply message disappeared: " + run.getAssistantMessageId())));
        List<AgentToolCallView> toolCalls = toolCallRepository.findByRunIdOrderByIterationAsc(run.getId())
                .stream()
                .map(this::toToolCallView)
                .toList();
        AgentToolCallView pendingApproval = toolCalls.stream()
                .filter(call -> TOOL_PENDING_APPROVAL.equals(call.status()))
                .reduce((first, second) -> second)
                .orElse(null);
        return new AgentRunView(
                run.getId(),
                run.getSessionId(),
                run.getOwnerUserId(),
                run.getModelCode(),
                run.getKind(),
                run.getStatus(),
                run.getBillingStatus(),
                run.getUnitCost(),
                run.getActualCost(),
                run.getErrorCode(),
                run.getErrorMessage(),
                run.getCreatedAt(),
                run.getUpdatedAt(),
                AssistantService.toMessageView(userMessage),
                assistantMessage,
                readStoredJson(run.getPlanJson()),
                run.getIterationCount(),
                run.getMaxSteps(),
                toolCalls,
                pendingApproval);
    }

    private AgentToolCallView toToolCallView(AssistantToolCallEntity call) {
        return new AgentToolCallView(
                call.getId(),
                call.getRunId(),
                call.getSessionId(),
                call.getOwnerUserId(),
                call.getIteration(),
                call.getToolName(),
                readStoredJson(call.getArgumentsJson()),
                call.getStatus(),
                call.isRequiresApproval(),
                readStoredJson(call.getResultJson()),
                call.getErrorCode(),
                call.getErrorMessage(),
                call.getDecidedByUserId(),
                call.getDecidedAt(),
                call.getCreatedAt(),
                call.getUpdatedAt());
    }

    private JsonNode readStoredJson(String json) {
        if (json == null) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored assistant JSON is invalid.", exception);
        }
    }

    private String resolveApiKey(String envName) {
        if (!StringUtils.hasText(envName)) {
            return null;
        }
        return environment.getProperty(envName.trim());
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

    private static int validateMaxSteps(Integer maxSteps) {
        if (maxSteps == null) {
            return DEFAULT_MAX_STEPS;
        }
        if (maxSteps < MIN_MAX_STEPS || maxSteps > MAX_ALLOWED_STEPS) {
            throw new ValidationException("INVALID_MAX_STEPS", "maxSteps must be between 1 and 10.");
        }
        return maxSteps;
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private static String errorCode(RuntimeException exception) {
        if (exception instanceof TextProviderException providerException) {
            return providerException.code();
        }
        if (exception instanceof DomainException domainException) {
            return domainException.code();
        }
        return FAILED_DEFAULT_CODE;
    }

    private static String safeErrorMessage(RuntimeException exception) {
        if (exception instanceof TextProviderException || exception instanceof DomainException) {
            String message = exception.getMessage();
            if (StringUtils.hasText(message)) {
                return limited(message, MAX_ERROR_MESSAGE_LENGTH);
            }
        }
        return FAILED_DEFAULT_MESSAGE;
    }

    private static String limited(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private sealed interface Prepared permits ReplayRun, NewRun {
    }

    private record ReplayRun(AgentRunView view) implements Prepared {
    }

    private record NewRun(long runId) implements Prepared {
    }

    private record IterationStart(
            boolean stop, AgentRunView view, TextModelSpec model, List<TextProviderMessage> messages) {
        static IterationStart stopped(AgentRunView view) {
            return new IterationStart(true, view, null, List.of());
        }

        static IterationStart proceed(TextModelSpec model, List<TextProviderMessage> messages) {
            return new IterationStart(false, null, model, messages);
        }
    }

    private record StepOutcome(boolean stop, AgentRunView view, Long toolCallId) {
        static StepOutcome stopped(AgentRunView view) {
            return new StepOutcome(true, view, null);
        }

        static StepOutcome continueLoop() {
            return new StepOutcome(false, null, null);
        }

        static StepOutcome executeTool(long toolCallId) {
            return new StepOutcome(false, null, toolCallId);
        }
    }

    private record ToolExecutionClaim(
            boolean stop,
            AgentRunView view,
            Long toolCallId,
            String toolName,
            JsonNode arguments,
            long ownerUserId) {
    }

    private record ToolExecutionOutcome(
            boolean success, String resultJson, String errorCode, String errorMessage) {
    }

    private record ToolRecordOutcome(boolean stop, AgentRunView view) {
    }
}
