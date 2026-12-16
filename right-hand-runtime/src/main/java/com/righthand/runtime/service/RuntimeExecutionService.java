package com.righthand.runtime.service;

import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.model.service.ModelCatalogService;
import com.righthand.model.service.TextModelSpec;
import com.righthand.provider.core.text.TextProviderClient;
import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentEntity;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentRepository;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentVersionEntity;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentVersionRepository;
import com.righthand.runtime.infrastructure.persistence.RuntimeRunEntity;
import com.righthand.runtime.infrastructure.persistence.RuntimeRunEventEntity;
import com.righthand.runtime.infrastructure.persistence.RuntimeRunEventRepository;
import com.righthand.runtime.infrastructure.persistence.RuntimeRunRepository;
import com.righthand.runtime.infrastructure.persistence.RuntimeTestGrantEntity;
import com.righthand.sandbox.config.SandboxProperties;
import com.righthand.sandbox.service.SandboxService;
import com.righthand.sandbox.service.SandboxSessionView;
import com.righthand.skill.service.SkillLifecycleService;
import com.righthand.skill.service.SkillLifecycleViews;
import com.righthand.skill.service.SkillInputValue;
import com.righthand.skill.service.SkillRunView;
import com.righthand.skill.service.SkillRuntimeService;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.DomainException;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class RuntimeExecutionService {
    private static final Logger LOG = LoggerFactory.getLogger(RuntimeExecutionService.class);
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_EVENT_PAGE_SIZE = 200;
    private static final Set<String> MEMBER_TYPES = Set.of("SKILL", "AGENT");
    private static final Set<String> TERMINAL_STATUSES = Set.of("SUCCEEDED", "FAILED", "CANCELLED");
    static final int MAX_OUTPUT_LENGTH = 100_000;

    private final RuntimeRunRepository runRepository;
    private final RuntimeRunEventRepository eventRepository;
    private final RuntimeAgentRepository agentRepository;
    private final RuntimeAgentVersionRepository versionRepository;
    private final SkillRuntimeService skillRuntimeService;
    private final SkillLifecycleService skillLifecycleService;
    private final RuntimeTestGrantService testGrantService;
    private final ModelCatalogService modelCatalogService;
    private final SandboxService sandboxService;
    private final SandboxProperties sandboxProperties;
    private final RuntimeSandboxAgentLoop sandboxAgentLoop;
    private final List<TextProviderClient> providerClients;
    private final Environment environment;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public RuntimeExecutionService(
            RuntimeRunRepository runRepository,
            RuntimeRunEventRepository eventRepository,
            RuntimeAgentRepository agentRepository,
            RuntimeAgentVersionRepository versionRepository,
            SkillRuntimeService skillRuntimeService,
            SkillLifecycleService skillLifecycleService,
            RuntimeTestGrantService testGrantService,
            ModelCatalogService modelCatalogService,
            SandboxService sandboxService,
            SandboxProperties sandboxProperties,
            List<TextProviderClient> providerClients,
            Environment environment,
            ObjectMapper objectMapper,
            Clock clock) {
        this.runRepository = runRepository;
        this.eventRepository = eventRepository;
        this.agentRepository = agentRepository;
        this.versionRepository = versionRepository;
        this.skillRuntimeService = skillRuntimeService;
        this.skillLifecycleService = skillLifecycleService;
        this.testGrantService = testGrantService;
        this.modelCatalogService = modelCatalogService;
        this.sandboxService = sandboxService;
        this.sandboxProperties = sandboxProperties;
        this.sandboxAgentLoop = new RuntimeSandboxAgentLoop(sandboxService, objectMapper, clock);
        this.providerClients = providerClients;
        this.environment = environment;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public RuntimeViews.RuntimeRunView invoke(
            String memberType,
            String memberCode,
            String clientRequestId,
            String modelCode,
            String capabilityCode,
            String prompt,
            Map<String, String> input,
            Long parentRunId,
            Long projectId,
            Long episodeId,
            Long workspaceId,
            Long grantId,
            LocalPrincipal actor) {
        String normalizedType = normalizeMemberType(memberType);
        String normalizedCode = requireText(memberCode, "RUNTIME_MEMBER_CODE_REQUIRED", "memberCode is required.").trim();
        String normalizedClientRequestId = requireText(
                clientRequestId, "RUNTIME_CLIENT_REQUEST_ID_REQUIRED", "clientRequestId is required.").trim();
        if (normalizedClientRequestId.length() > 64) {
            throw new ValidationException(
                    "INVALID_CLIENT_REQUEST_ID", "clientRequestId must not exceed 64 characters.");
        }
        if (prompt != null && prompt.length() > 100_000) {
            throw new ValidationException("RUNTIME_PROMPT_TOO_LONG", "prompt is too long.");
        }
        Map<String, String> normalizedInput = input == null ? Map.of() : new LinkedHashMap<>(input);
        RuntimeRunEntity existing = runRepository
                .findByOwnerUserIdAndClientRequestId(actor.id(), normalizedClientRequestId).orElse(null);
        if (existing != null) {
            if (!existing.getMemberType().equals(normalizedType)
                    || !existing.getMemberCode().equals(normalizedCode)
                    || !Objects.equals(existing.getPrompt(), prompt)
                    || !readInput(existing.getInputJson()).equals(normalizedInput)
                    || (StringUtils.hasText(modelCode)
                            && !Objects.equals(existing.getModelCode(), modelCode.trim()))) {
                throw new ConflictException(
                        "RUNTIME_RUN_IDEMPOTENCY_CONFLICT",
                        "The clientRequestId was already used with a different runtime request.");
            }
            return toView(existing);
        }
        long memberId = resolveMemberId(normalizedType, normalizedCode);
        RuntimeTestGrantEntity grant = grantId == null
                ? null : testGrantService.requireUsable(grantId, actor, normalizedType, memberId);
        RuntimeRunEntity run;
        if ("SKILL".equals(normalizedType)) {
            String skillInput = StringUtils.hasText(prompt) ? prompt : inputText(normalizedInput);
            SkillLifecycleViews.SkillRuntimeRunView skillView = skillRuntimeService.invoke(
                    normalizedCode, modelCode, normalizedClientRequestId, skillInput,
                    toInputValues(normalizedInput), actor);
            SkillRunView skillRun = skillView.run();
            Instant now = clock.instant();
            run = new RuntimeRunEntity(
                    "SKILL", skillRun.skillId(), normalizedCode, skillRun.skillVersionId(),
                    actor.id(), skillRun.modelCode(), capabilityCode, normalizedClientRequestId,
                    prompt, writeInput(normalizedInput), parentRunId, projectId, episodeId,
                    workspaceId, now);
            run.setDelegatedRunId(skillRun.id());
            applySkillRun(run, skillRun, now);
            run = runRepository.save(run);
        } else {
            RuntimeAgentEntity agent = requireCallableAgentByCode(normalizedCode, actor);
            RuntimeAgentVersionEntity version = versionRepository
                    .findByIdAndAgentId(agent.getCurrentVersionId(), agent.getId())
                    .orElseThrow(() -> new IllegalStateException(
                            "Runtime agent current version is missing: " + agent.getId()));
            RuntimeAgentPayload payload = readPayload(version.getPayloadJson());
            String effectiveModelCode = StringUtils.hasText(modelCode)
                    ? modelCode.trim() : payload.defaultModelCode();
            if (!StringUtils.hasText(effectiveModelCode)) {
                throw new ValidationException(
                        "RUNTIME_MODEL_REQUIRED", "modelCode is required for this runtime agent.");
            }
            String capability = StringUtils.hasText(capabilityCode)
                    ? capabilityCode.trim() : payload.modelCapabilityCode();
            Instant now = clock.instant();
            run = runRepository.save(new RuntimeRunEntity(
                    "AGENT", agent.getId(), agent.getAgentCode(), version.getId(), actor.id(),
                    effectiveModelCode, capability, normalizedClientRequestId, prompt,
                    writeInput(normalizedInput), parentRunId, projectId, episodeId, workspaceId, now));
            List<String> missing = missingRequired(payload.inputSchemaJson(), normalizedInput);
            if (!missing.isEmpty()) {
                run.markWaitingInput(now);
                run = runRepository.save(run);
            } else {
                executeAgent(run, payload, effectiveModelCode, prompt, normalizedInput);
                run = runRepository.save(run);
            }
        }
        syncEvents(run);
        if (grant != null) {
            testGrantService.consume(grant, normalizedClientRequestId, run.getId());
        }
        return toView(run);
    }

    @Transactional(readOnly = true)
    public RuntimeViews.RuntimeRunView getRun(long runId, LocalPrincipal actor) {
        RuntimeRunEntity run = requireRun(runId);
        requireAccess(run, actor);
        return toView(run);
    }

    @Transactional(readOnly = true)
    public PageResult<RuntimeViews.RuntimeRunView> history(
            int page, int size, String memberType, String memberCode, String status,
            LocalPrincipal actor) {
        validatePage(page, size);
        Specification<RuntimeRunEntity> spec = (root, query, cb) ->
                cb.equal(root.get("ownerUserId"), actor.id());
        if (StringUtils.hasText(memberType)) {
            String normalizedType = memberType.trim().toUpperCase();
            spec = spec.and((root, query, cb) -> cb.equal(root.get("memberType"), normalizedType));
        }
        if (StringUtils.hasText(memberCode)) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("memberCode"), memberCode.trim()));
        }
        if (StringUtils.hasText(status)) {
            String normalizedStatus = status.trim().toUpperCase();
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), normalizedStatus));
        }
        Page<RuntimeRunEntity> result = runRepository.findAll(
                spec, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")));
        return new PageResult<>(
                result.getContent().stream().map(this::toView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional
    public RuntimeViews.RuntimeRunView respond(
            long runId, Map<String, String> values, String answer, LocalPrincipal actor) {
        RuntimeRunEntity run = requireRun(runId);
        requireAccess(run, actor);
        if (!"WAITING_INPUT".equals(run.getStatus())) {
            throw new ConflictException(
                    "RUNTIME_RUN_NOT_WAITING_INPUT", "Runtime run is not waiting for input.");
        }
        if ((values == null || values.isEmpty()) && !StringUtils.hasText(answer)) {
            throw new ValidationException(
                    "RUNTIME_INPUT_REQUIRED", "values or answer is required.");
        }
        Map<String, String> merged = new LinkedHashMap<>(readInput(run.getInputJson()));
        if (values != null) {
            merged.putAll(values);
        }
        if (StringUtils.hasText(answer)) {
            List<String> missingNames = missingForRun(run, merged);
            String answerField = missingNames.size() == 1 ? missingNames.getFirst() : "answer";
            merged.put(answerField, answer);
        }
        Instant now = clock.instant();
        if ("SKILL".equals(run.getMemberType())) {
            SkillLifecycleViews.SkillRuntimeRunView skillView = skillRuntimeService.respond(
                    run.getDelegatedRunId(), null, null, null,
                    toInputValues(merged), actor);
            run.updateInput(writeInput(merged), now);
            applySkillRun(run, skillView.run(), now);
            run = runRepository.save(run);
            syncEvents(run);
            return toView(run);
        }
        RuntimeAgentVersionEntity version = versionRepository.findById(run.getMemberVersionId()).orElse(null);
        if (version == null) {
            throw new IllegalStateException(
                    "Runtime agent version disappeared: " + run.getMemberVersionId());
        }
        RuntimeAgentPayload payload = readPayload(version.getPayloadJson());
        List<String> missing = missingRequired(payload.inputSchemaJson(), merged);
        if (!missing.isEmpty()) {
            run.updateInput(writeInput(merged), now);
            run.markWaitingInput(now);
            run = runRepository.save(run);
            syncEvents(run);
            return toView(run);
        }
        run.updateInput(writeInput(merged), now);
        run.markRunning(now);
        executeAgent(run, payload, run.getModelCode(), run.getPrompt(), merged);
        run = runRepository.save(run);
        syncEvents(run);
        return toView(run);
    }

    @Transactional
    public RuntimeViews.RuntimeRunView cancel(long runId, LocalPrincipal actor) {
        RuntimeRunEntity run = requireRun(runId);
        requireAccess(run, actor);
        if (TERMINAL_STATUSES.contains(run.getStatus())) {
            return toView(run);
        }
        Instant now = clock.instant();
        if (run.getDelegatedRunId() != null) {
            SkillLifecycleViews.SkillRuntimeRunView skillView =
                    skillRuntimeService.cancel(run.getDelegatedRunId(), actor);
            applySkillRun(run, skillView.run(), now);
        } else {
            run.markCancelled("RUNTIME_RUN_CANCELLED", "Runtime run was cancelled.", now);
        }
        run = runRepository.save(run);
        syncEvents(run);
        return toView(run);
    }

    @Transactional(readOnly = true)
    public RuntimeViews.RuntimeRunEventSlice listEvents(
            long runId, long afterSeq, int limit, LocalPrincipal actor) {
        if (afterSeq < 0) {
            throw new ValidationException("INVALID_AFTER_SEQ", "afterSeq must not be negative.");
        }
        if (limit < 1 || limit > MAX_EVENT_PAGE_SIZE) {
            throw new ValidationException(
                    "INVALID_EVENT_PAGE_SIZE", "Event page size must be between 1 and 200.");
        }
        RuntimeRunEntity run = requireRun(runId);
        requireAccess(run, actor);
        List<RuntimeRunEventEntity> events = eventRepository
                .findByRunIdAndSeqGreaterThanOrderBySeqAsc(runId, afterSeq, PageRequest.of(0, limit + 1));
        boolean hasMore = events.size() > limit;
        List<RuntimeViews.RuntimeRunEventView> items = events.stream()
                .limit(limit)
                .map(RuntimeExecutionService::toEventView)
                .toList();
        long nextAfterSeq = items.isEmpty() ? afterSeq : items.getLast().seq();
        return new RuntimeViews.RuntimeRunEventSlice(items, hasMore, nextAfterSeq);
    }

    private void executeAgent(
            RuntimeRunEntity run,
            RuntimeAgentPayload payload,
            String modelCode,
            String prompt,
            Map<String, String> input) {
        Instant now = clock.instant();
        TextModelSpec model = modelCatalogService.requireTextModel(modelCode);
        Optional<TextProviderClient> client = providerClients.stream()
                .filter(candidate -> candidate.protocol().equals(model.protocol()))
                .findFirst();
        if (client.isEmpty()) {
            run.markFailed(
                    "PROVIDER_NOT_FOUND", "No text provider adapter supports this protocol.", now);
            return;
        }
        if (sandboxProperties.isEnabled()) {
            executeAgentWithSandbox(run, payload, model, client.get(), prompt, input);
            return;
        }
        String systemPrompt = payload.systemPrompt() == null ? "" : payload.systemPrompt();
        StringBuilder userText = new StringBuilder(prompt == null ? "" : prompt);
        if (!input.isEmpty()) {
            if (!userText.isEmpty()) {
                userText.append("\n\n");
            }
            userText.append("Provided inputs:\n");
            for (Map.Entry<String, String> entry : input.entrySet()) {
                userText.append("- ").append(entry.getKey()).append(": ").append(entry.getValue()).append('\n');
            }
        }
        List<TextProviderMessage> messages = List.of(
                new TextProviderMessage("system", systemPrompt),
                new TextProviderMessage("user", userText.toString()));
        try {
            TextProviderResult result = client.get().complete(new TextProviderRequest(
                    model.providerCode(),
                    model.baseUrl(),
                    resolveApiKey(model.apiKeyEnv()),
                    model.modelCode(),
                    messages));
            if (result == null || !StringUtils.hasText(result.content())) {
                run.markFailed(
                        "PROVIDER_EMPTY_RESULT", "Text provider returned no content.", now);
                return;
            }
            if (result.content().length() > MAX_OUTPUT_LENGTH) {
                run.markFailed(
                        "PROVIDER_RESPONSE_TOO_LONG",
                        "Text provider response exceeds the allowed length.", now);
                return;
            }
            run.markSucceeded(result.content(), now);
        } catch (TextProviderException exception) {
            run.markFailed(
                    exception.code(),
                    StringUtils.hasText(exception.getMessage())
                            ? exception.getMessage() : "Runtime agent execution failed.",
                    now);
        } catch (RuntimeException exception) {
            run.markFailed(
                    "RUNTIME_AGENT_EXECUTION_FAILED", "Runtime agent execution failed.", now);
        }
    }

    private void executeAgentWithSandbox(
            RuntimeRunEntity run,
            RuntimeAgentPayload payload,
            TextModelSpec model,
            TextProviderClient client,
            String prompt,
            Map<String, String> input) {
        syncEvents(run);
        SandboxSessionView session;
        try {
            session = sandboxService.createSession(run.getOwnerUserId(), run.getId(), null, null);
        } catch (DomainException exception) {
            run.markFailed(
                    exception.code(),
                    StringUtils.hasText(exception.getMessage())
                            ? exception.getMessage() : "Sandbox session creation failed.",
                    clock.instant());
            return;
        } catch (RuntimeException exception) {
            run.markFailed(
                    "RUNTIME_AGENT_SANDBOX_FAILED",
                    "Sandbox session could not be created.",
                    clock.instant());
            return;
        }
        try {
            appendEvent(run, "sandbox.created", Map.of(
                    "sessionId", session.id(), "template", session.template()));
            sandboxAgentLoop.execute(
                    run, payload, model, client, resolveApiKey(model.apiKeyEnv()), prompt, input,
                    session, (eventType, extra) -> appendEvent(run, eventType, extra));
        } catch (TextProviderException exception) {
            markSandboxRunFailed(
                    run,
                    exception.code(),
                    StringUtils.hasText(exception.getMessage())
                            ? exception.getMessage() : "Runtime agent execution failed.");
        } catch (RuntimeException exception) {
            markSandboxRunFailed(
                    run, "RUNTIME_AGENT_EXECUTION_FAILED", "Runtime agent execution failed.");
        } finally {
            terminateSandboxSession(run, session);
        }
    }

    private void markSandboxRunFailed(RuntimeRunEntity run, String errorCode, String message) {
        if (!TERMINAL_STATUSES.contains(run.getStatus())) {
            run.markFailed(errorCode, message, clock.instant());
        }
    }

    private void terminateSandboxSession(RuntimeRunEntity run, SandboxSessionView session) {
        try {
            sandboxService.terminateSession(session.id(), run.getOwnerUserId(), false);
        } catch (RuntimeException exception) {
            String detail = exception instanceof DomainException domain
                    ? domain.code() : exception.getClass().getSimpleName();
            LOG.warn(
                    "Runtime sandbox session cleanup failed runId={} sessionId={} error={}",
                    run.getId(), session.id(), detail);
        }
    }

    private void applySkillRun(RuntimeRunEntity run, SkillRunView skillRun, Instant now) {
        switch (skillRun.status()) {
            case "WAITING_INPUT" -> run.markWaitingInput(now);
            case "RUNNING" -> run.markRunning(now);
            case "SUCCEEDED" -> run.markSucceeded(skillRun.output(), now);
            case "FAILED" -> run.markFailed(skillRun.errorCode(), skillRun.errorMessage(), now);
            case "CANCELLED" -> run.markCancelled(skillRun.errorCode(), skillRun.errorMessage(), now);
            default -> throw new IllegalStateException(
                    "Unsupported skill run status: " + skillRun.status());
        }
    }

    private void syncEvents(RuntimeRunEntity run) {
        List<RuntimeRunEventEntity> events = eventRepository.findByRunIdOrderBySeqAsc(run.getId());
        if (events.isEmpty()) {
            appendEvent(run, "run.started", Map.of());
        }
        if ("WAITING_INPUT".equals(run.getStatus())
                && events.stream().noneMatch(event -> "input.required".equals(event.getEventType()))) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("missingInputs", missingForRun(run, readInput(run.getInputJson())));
            appendEvent(run, "input.required", payload);
        }
        String terminalEvent = switch (run.getStatus()) {
            case "SUCCEEDED" -> "run.succeeded";
            case "FAILED" -> "run.failed";
            case "CANCELLED" -> "run.cancelled";
            default -> null;
        };
        if (terminalEvent != null
                && events.stream().noneMatch(event -> terminalEvent.equals(event.getEventType()))) {
            Map<String, Object> payload = new LinkedHashMap<>();
            if (run.getErrorCode() != null) {
                payload.put("errorCode", run.getErrorCode());
            }
            appendEvent(run, terminalEvent, payload);
        }
    }

    private void appendEvent(RuntimeRunEntity run, String eventType, Map<String, Object> extra) {
        long seq = eventRepository.findMaxSeq(run.getId()) + 1L;
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("runId", run.getId());
        payload.put("status", run.getStatus());
        payload.put("memberType", run.getMemberType());
        payload.put("memberCode", run.getMemberCode());
        payload.putAll(extra);
        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(payload);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Runtime run event could not be serialized.", exception);
        }
        eventRepository.save(new RuntimeRunEventEntity(
                run.getId(), seq, eventType, payloadJson, clock.instant()));
    }

    private RuntimeViews.RuntimeRunView toView(RuntimeRunEntity run) {
        Map<String, String> input = readInput(run.getInputJson());
        List<String> missingInputs = "WAITING_INPUT".equals(run.getStatus())
                ? missingForRun(run, input) : List.of();
        return new RuntimeViews.RuntimeRunView(
                run.getId(), run.getMemberType(), run.getMemberId(), run.getMemberCode(),
                run.getMemberVersionId(), run.getOwnerUserId(), run.getModelCode(),
                run.getCapabilityCode(), run.getClientRequestId(), run.getPrompt(), input,
                run.getOutputText(), run.getErrorCode(), run.getErrorMessage(), run.getStatus(),
                run.getDelegatedRunId(), run.getParentRunId(), run.getProjectId(),
                run.getEpisodeId(), run.getWorkspaceId(), run.getCreatedAt(),
                run.getUpdatedAt(), run.getCompletedAt(), missingInputs);
    }

    private List<String> missingForRun(RuntimeRunEntity run, Map<String, String> input) {
        if (!"AGENT".equals(run.getMemberType())) {
            return List.of();
        }
        return versionRepository.findById(run.getMemberVersionId())
                .map(version -> missingRequired(readPayload(version.getPayloadJson()).inputSchemaJson(), input))
                .orElse(List.of());
    }

    private List<String> missingRequired(String inputSchemaJson, Map<String, String> input) {
        if (!StringUtils.hasText(inputSchemaJson)) {
            return List.of();
        }
        JsonNode schema;
        try {
            schema = objectMapper.readTree(inputSchemaJson);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored runtime input schema is not valid JSON.", exception);
        }
        if (schema == null || !schema.isObject()) {
            return List.of();
        }
        JsonNode required = schema.get("required");
        if (required == null || !required.isArray()) {
            return List.of();
        }
        List<String> missing = new ArrayList<>();
        for (JsonNode nameNode : required) {
            if (nameNode.isString()) {
                String name = nameNode.stringValue();
                if (!input.containsKey(name)) {
                    missing.add(name);
                }
            }
        }
        return missing;
    }

    private long resolveMemberId(String memberType, String memberCode) {
        if ("SKILL".equals(memberType)) {
            return skillLifecycleService.findSkillByCode(memberCode)
                    .orElseThrow(() -> new NotFoundException("SKILL_NOT_FOUND", "Skill was not found."))
                    .id();
        }
        RuntimeAgentEntity agent = agentRepository.findByAgentCode(memberCode)
                .filter(candidate -> candidate.getDeletedAt() == null)
                .orElseThrow(() -> new NotFoundException(
                        "RUNTIME_AGENT_NOT_FOUND", "Runtime agent was not found."));
        return agent.getId();
    }

    private RuntimeAgentEntity requireCallableAgentByCode(String memberCode, LocalPrincipal actor) {
        RuntimeAgentEntity agent = agentRepository.findByAgentCode(memberCode)
                .filter(candidate -> candidate.getDeletedAt() == null)
                .filter(candidate -> "ACTIVE".equals(candidate.getStatus()))
                .filter(candidate -> candidate.getCurrentVersionId() != null)
                .orElseThrow(() -> new NotFoundException(
                        "RUNTIME_AGENT_NOT_FOUND", "Runtime agent was not found."));
        if (!"PUBLIC".equals(agent.getVisibility())
                && agent.getOwnerUserId() != actor.id()
                && !actor.isAdmin()) {
            throw new NotFoundException("RUNTIME_AGENT_NOT_FOUND", "Runtime agent was not found.");
        }
        return agent;
    }

    private RuntimeRunEntity requireRun(long runId) {
        return runRepository.findById(runId)
                .orElseThrow(() -> new NotFoundException(
                        "RUNTIME_RUN_NOT_FOUND", "Runtime run was not found."));
    }

    private void requireAccess(RuntimeRunEntity run, LocalPrincipal actor) {
        if (run.getOwnerUserId() != actor.id() && !actor.isAdmin()) {
            throw new ForbiddenException(
                    "RUNTIME_RUN_ACCESS_DENIED", "You do not have access to this runtime run.");
        }
    }

    private RuntimeAgentPayload readPayload(String payloadJson) {
        try {
            return objectMapper.readValue(payloadJson, RuntimeAgentPayload.class);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored runtime agent payload is not valid JSON.", exception);
        }
    }

    private Map<String, String> readInput(String inputJson) {
        if (!StringUtils.hasText(inputJson)) {
            return Map.of();
        }
        try {
            LinkedHashMap<String, String> stored =
                    objectMapper.readValue(inputJson, new TypeReference<LinkedHashMap<String, String>>() {});
            return stored == null ? Map.of() : stored;
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored runtime run input is not valid JSON.", exception);
        }
    }

    private String writeInput(Map<String, String> input) {
        try {
            return objectMapper.writeValueAsString(input);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Runtime run input could not be serialized.", exception);
        }
    }

    private static List<SkillInputValue> toInputValues(Map<String, String> input) {
        List<SkillInputValue> values = new ArrayList<>();
        for (Map.Entry<String, String> entry : input.entrySet()) {
            values.add(new SkillInputValue(entry.getKey(), entry.getValue()));
        }
        return values;
    }

    private static String inputText(Map<String, String> input) {
        if (input.isEmpty()) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, String> entry : input.entrySet()) {
            if (!text.isEmpty()) {
                text.append('\n');
            }
            text.append(entry.getKey()).append(": ").append(entry.getValue());
        }
        return text.toString();
    }

    private String resolveApiKey(String envName) {
        if (!StringUtils.hasText(envName)) {
            return null;
        }
        return environment.getProperty(envName.trim());
    }

    private static RuntimeViews.RuntimeRunEventView toEventView(RuntimeRunEventEntity event) {
        return new RuntimeViews.RuntimeRunEventView(
                event.getSeq(), event.getEventType(), event.getPayloadJson(), event.getCreatedAt());
    }

    private static String normalizeMemberType(String memberType) {
        if (!StringUtils.hasText(memberType)) {
            throw new ValidationException(
                    "RUNTIME_MEMBER_TYPE_REQUIRED", "memberType must be SKILL or AGENT.");
        }
        String normalized = memberType.trim().toUpperCase();
        if (!MEMBER_TYPES.contains(normalized)) {
            throw new ValidationException(
                    "INVALID_RUNTIME_MEMBER_TYPE", "memberType must be SKILL or AGENT.");
        }
        return normalized;
    }

    private static String requireText(String value, String code, String message) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException(code, message);
        }
        return value;
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException(
                    "INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }
}
