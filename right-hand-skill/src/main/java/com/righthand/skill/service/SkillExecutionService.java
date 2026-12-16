package com.righthand.skill.service;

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
import com.righthand.skill.infrastructure.persistence.SkillResourceEntity;
import com.righthand.skill.infrastructure.persistence.SkillResourceRepository;
import com.righthand.skill.infrastructure.persistence.SkillRunEntity;
import com.righthand.skill.infrastructure.persistence.SkillRunRepository;
import com.righthand.skill.infrastructure.persistence.SkillRunStepEntity;
import com.righthand.skill.infrastructure.persistence.SkillRunStepRepository;
import com.righthand.skill.infrastructure.persistence.SkillVersionEntity;
import com.righthand.skill.infrastructure.persistence.SkillVersionRepository;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service
public class SkillExecutionService {
    private static final Logger LOG = LoggerFactory.getLogger(SkillExecutionService.class);
    private static final String RUNNING_STATUS = "RUNNING";
    private static final String WAITING_INPUT_STATUS = "WAITING_INPUT";
    private static final String FROZEN_BILLING_STATUS = "FROZEN";
    private static final String STEP_SUCCEEDED = "SUCCEEDED";
    private static final String STEP_FAILED = "FAILED";
    private static final String CANCELLED_ERROR_CODE = "SKILL_RUN_CANCELLED";
    private static final String CANCELLED_ERROR_MESSAGE = "Skill run was cancelled.";
    private static final String BILLING_BIZ_TYPE = "SKILL_RUN";
    private static final String IDEMPOTENCY_CONFLICT_CODE = "SKILL_RUN_IDEMPOTENCY_CONFLICT";
    private static final String IDEMPOTENCY_CONFLICT_MESSAGE =
            "The clientRequestId was already used with a different skill run request.";
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_MODEL_CODE_LENGTH = 128;
    private static final int MAX_INPUT_LENGTH = 100_000;
    private static final int MAX_OUTPUT_LENGTH = 100_000;
    private static final int MAX_CLIENT_REQUEST_ID_LENGTH = 128;
    private static final int MAX_ERROR_MESSAGE_LENGTH = 500;
    private static final int MAX_RESOURCE_CONTEXT_CHARS = 200_000;

    private final SkillVersionRepository versionRepository;
    private final SkillRunRepository runRepository;
    private final SkillRunStepRepository stepRepository;
    private final SkillResourceRepository resourceRepository;
    private final ModelCatalogService modelCatalogService;
    private final BillingService billingService;
    private final List<TextProviderClient> providerClients;
    private final Environment environment;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final TransactionTemplate transactions;

    public SkillExecutionService(
            SkillVersionRepository versionRepository,
            SkillRunRepository runRepository,
            SkillRunStepRepository stepRepository,
            SkillResourceRepository resourceRepository,
            ModelCatalogService modelCatalogService,
            BillingService billingService,
            List<TextProviderClient> providerClients,
            Environment environment,
            ObjectMapper objectMapper,
            Clock clock,
            PlatformTransactionManager transactionManager) {
        this.versionRepository = versionRepository;
        this.runRepository = runRepository;
        this.stepRepository = stepRepository;
        this.resourceRepository = resourceRepository;
        this.modelCatalogService = modelCatalogService;
        this.billingService = billingService;
        this.providerClients = providerClients;
        this.environment = environment;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    public SkillRunView complete(
            long versionId,
            String modelCode,
            String input,
            String clientRequestId,
            List<SkillInputValue> inputValues,
            LocalPrincipal actor) {
        String normalizedModelCode = validateModelCode(modelCode);
        String normalizedInput = validateInput(input);
        String normalizedClientRequestId = validateClientRequestId(clientRequestId);
        Map<String, String> normalizedInputValues = normalizeInputValues(inputValues);
        PreparedRun prepared = transactions.execute(status -> prepare(
                versionId,
                normalizedModelCode,
                normalizedInput,
                normalizedClientRequestId,
                normalizedInputValues,
                actor));
        if (prepared instanceof ReadyRun ready) {
            return ready.view();
        }
        return execute((ExecutionPlan) prepared);
    }

    @Transactional(readOnly = true)
    public SkillRunView getRunForAdmin(long runId) {
        SkillRunEntity run = runRepository.findById(runId)
                .orElseThrow(() -> new NotFoundException("SKILL_RUN_NOT_FOUND", "Skill run was not found."));
        return toView(run);
    }

    @Transactional(readOnly = true)
    public PageResult<SkillRunView> searchRuns(
            Long skillId, Long ownerUserId, String status, int page, int size) {
        validatePage(page, size);
        Specification<SkillRunEntity> spec = (root, query, criteriaBuilder) -> criteriaBuilder.conjunction();
        if (skillId != null) {
            spec = spec.and((root, query, criteriaBuilder) ->
                    criteriaBuilder.equal(root.get("skillId"), skillId));
        }
        if (ownerUserId != null) {
            spec = spec.and((root, query, criteriaBuilder) ->
                    criteriaBuilder.equal(root.get("ownerUserId"), ownerUserId));
        }
        if (StringUtils.hasText(status)) {
            String normalizedStatus = status.trim().toUpperCase();
            spec = spec.and((root, query, criteriaBuilder) ->
                    criteriaBuilder.equal(root.get("status"), normalizedStatus));
        }
        Page<SkillRunEntity> runs = runRepository.findAll(
                spec, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")));
        List<SkillRunView> items = runs.getContent().stream().map(this::toView).toList();
        return new PageResult<>(items, page, size, runs.getTotalElements());
    }

    @Transactional(readOnly = true)
    public SkillRunView getRun(long runId, LocalPrincipal actor) {
        SkillRunEntity run = runRepository.findById(runId)
                .orElseThrow(() -> new NotFoundException("SKILL_RUN_NOT_FOUND", "Skill run was not found."));
        requireRunAccess(run, actor);
        return toView(run);
    }

    @Transactional(readOnly = true)
    public PageResult<SkillRunView> listRuns(int page, int size, LocalPrincipal actor) {
        validatePage(page, size);
        Page<SkillRunEntity> runs = runRepository.findByOwnerUserIdOrderByCreatedAtDescIdDesc(
                actor.id(), PageRequest.of(page, size));
        List<SkillRunView> items = runs.getContent().stream().map(this::toView).toList();
        return new PageResult<>(items, page, size, runs.getTotalElements());
    }

    public SkillRunView provideInput(long runId, List<SkillInputValue> values, LocalPrincipal actor) {
        Map<String, String> incoming = normalizeInputValues(values);
        PreparedRun prepared = transactions.execute(status -> prepareProvideInput(runId, incoming, actor));
        if (prepared instanceof ReadyRun ready) {
            return ready.view();
        }
        return execute((ExecutionPlan) prepared);
    }

    public SkillRunView cancel(long runId, LocalPrincipal actor) {
        return transactions.execute(status -> cancelLocked(runId, actor));
    }

    private PreparedRun prepare(
            long versionId,
            String modelCode,
            String input,
            String clientRequestId,
            Map<String, String> inputValues,
            LocalPrincipal actor) {
        long ownerUserId = actor.id();
        Optional<SkillRunEntity> existing = runRepository
                .findByOwnerUserIdAndClientRequestId(ownerUserId, clientRequestId);
        if (existing.isPresent()) {
            return replayOrConflict(existing.get(), versionId, modelCode, input);
        }
        SkillVersionEntity version = versionRepository.findById(versionId)
                .orElseThrow(() -> new NotFoundException("SKILL_VERSION_NOT_FOUND", "Skill version was not found."));
        SkillManifest manifest = SkillManifest.parse(objectMapper, version.getManifestJson());
        TextModelSpec model = modelCatalogService.requireTextModel(modelCode);
        BigDecimal unitCost = model.unitCost().setScale(4, RoundingMode.HALF_UP);
        Instant now = clock.instant();
        String traceId = "skl_" + UUID.randomUUID().toString().replace("-", "");
        String inputValuesJson = inputValues.isEmpty() ? null : serializeInputValues(inputValues);
        int totalSteps = manifest.multiStep() ? manifest.stepInstructions().size() : 1;
        SkillRunEntity run;
        if (!manifest.missingInputs(inputValues).isEmpty()) {
            try {
                run = runRepository.saveAndFlush(SkillRunEntity.waitingForInput(
                        version.getSkillId(),
                        version.getId(),
                        ownerUserId,
                        model.modelCode(),
                        clientRequestId,
                        input,
                        inputValuesJson,
                        unitCost,
                        traceId,
                        totalSteps,
                        now));
            } catch (DataIntegrityViolationException exception) {
                throw idempotencyConflict();
            }
            return new ReadyRun(toView(run));
        }
        int currentStep = manifest.multiStep() ? 0 : 1;
        try {
            run = runRepository.saveAndFlush(SkillRunEntity.running(
                    version.getSkillId(),
                    version.getId(),
                    ownerUserId,
                    model.modelCode(),
                    clientRequestId,
                    input,
                    inputValuesJson,
                    unitCost,
                    traceId,
                    currentStep,
                    totalSteps,
                    now));
        } catch (DataIntegrityViolationException exception) {
            throw idempotencyConflict();
        }
        if (unitCost.signum() > 0) {
            billingService.reserve(ownerUserId, run.getId(), traceId, unitCost, BILLING_BIZ_TYPE);
        }
        return new ExecutionPlan(
                run.getId(), model, manifest, buildSystemPrompt(manifest, version.getId()), input, inputValues);
    }

    private PreparedRun prepareProvideInput(long runId, Map<String, String> incoming, LocalPrincipal actor) {
        SkillRunEntity run = runRepository.findByIdForUpdate(runId)
                .orElseThrow(() -> new NotFoundException("SKILL_RUN_NOT_FOUND", "Skill run was not found."));
        requireRunAccess(run, actor);
        if (!WAITING_INPUT_STATUS.equals(run.getStatus())) {
            return new ReadyRun(toView(run));
        }
        SkillVersionEntity version = versionRepository.findById(run.getSkillVersionId())
                .orElseThrow(() -> new IllegalStateException(
                        "Skill version disappeared: " + run.getSkillVersionId()));
        SkillManifest manifest = SkillManifest.parse(objectMapper, version.getManifestJson());
        Map<String, String> merged = new LinkedHashMap<>(readInputValues(run.getInputValuesJson()));
        merged.putAll(incoming);
        Instant now = clock.instant();
        if (!manifest.missingInputs(merged).isEmpty()) {
            run.updateInputValues(serializeInputValues(merged), now);
            runRepository.save(run);
            return new ReadyRun(toView(run));
        }
        TextModelSpec model = modelCatalogService.requireTextModel(run.getModelCode());
        String inputValuesJson = serializeInputValues(merged);
        run.updateInputValues(inputValuesJson, now);
        run.markRunning(now);
        if (!manifest.multiStep()) {
            run.advanceToStep(1, now);
        }
        if (run.getUnitCost().signum() > 0) {
            billingService.reserve(
                    run.getOwnerUserId(),
                    runId,
                    run.getBillingTraceId(),
                    run.getUnitCost(),
                    BILLING_BIZ_TYPE);
        }
        runRepository.save(run);
        return new ExecutionPlan(
                runId,
                model,
                manifest,
                buildSystemPrompt(manifest, version.getId()),
                run.getInputText(),
                Collections.unmodifiableMap(merged));
    }

    private SkillRunView cancelLocked(long runId, LocalPrincipal actor) {
        SkillRunEntity run = runRepository.findByIdForUpdate(runId)
                .orElseThrow(() -> new NotFoundException("SKILL_RUN_NOT_FOUND", "Skill run was not found."));
        requireRunAccess(run, actor);
        boolean running = RUNNING_STATUS.equals(run.getStatus());
        if (!running && !WAITING_INPUT_STATUS.equals(run.getStatus())) {
            return toView(run);
        }
        Instant now = clock.instant();
        if (running
                && run.getUnitCost().signum() > 0
                && FROZEN_BILLING_STATUS.equals(run.getBillingStatus())) {
            billingService.refund(
                    run.getOwnerUserId(),
                    runId,
                    run.getBillingTraceId(),
                    run.getUnitCost(),
                    BILLING_BIZ_TYPE);
        }
        run.markCancelled(CANCELLED_ERROR_CODE, CANCELLED_ERROR_MESSAGE, now);
        runRepository.save(run);
        return toView(run);
    }

    private SkillRunView execute(ExecutionPlan plan) {
        if (plan.manifest().multiStep()) {
            return executeSteps(plan);
        }
        TextProviderResult result;
        try {
            result = invokeProvider(plan.model(), singleStepMessages(plan));
        } catch (RuntimeException exception) {
            return completeWithFailure(plan.runId(), exception);
        }
        return transactions.execute(status -> completeSuccess(plan.runId(), result.content()));
    }

    private SkillRunView executeSteps(ExecutionPlan plan) {
        List<String> instructions = plan.manifest().stepInstructions();
        List<String> previousOutputs = new ArrayList<>();
        for (int stepNo = 1; stepNo <= instructions.size(); stepNo++) {
            String instruction = instructions.get(stepNo - 1);
            int currentStepNo = stepNo;
            Boolean proceed = transactions.execute(status -> beginStep(plan.runId(), currentStepNo));
            if (!Boolean.TRUE.equals(proceed)) {
                return readRunView(plan.runId());
            }
            TextProviderResult result;
            try {
                result = invokeProvider(plan.model(), stepMessages(plan, currentStepNo, previousOutputs));
            } catch (RuntimeException exception) {
                return completeStepFailure(plan.runId(), currentStepNo, instruction, exception);
            }
            StepOutcome outcome = transactions.execute(
                    status -> finishStep(plan, currentStepNo, instruction, result.content(), previousOutputs));
            if (!outcome.continueExecution()) {
                return outcome.view();
            }
        }
        return readRunView(plan.runId());
    }

    private Boolean beginStep(long runId, int stepNo) {
        SkillRunEntity run = runRepository.findByIdForUpdate(runId)
                .orElseThrow(() -> new IllegalStateException("Skill run disappeared: " + runId));
        if (!RUNNING_STATUS.equals(run.getStatus())) {
            return false;
        }
        run.advanceToStep(stepNo, clock.instant());
        runRepository.save(run);
        return true;
    }

    private StepOutcome finishStep(
            ExecutionPlan plan, int stepNo, String instruction, String output, List<String> previousOutputs) {
        SkillRunEntity run = runRepository.findByIdForUpdate(plan.runId())
                .orElseThrow(() -> new IllegalStateException("Skill run disappeared: " + plan.runId()));
        if (!RUNNING_STATUS.equals(run.getStatus())) {
            return new StepOutcome(toView(run), false);
        }
        Instant now = clock.instant();
        boolean lastStep = stepNo == plan.manifest().stepInstructions().size();
        stepRepository.save(new SkillRunStepEntity(
                plan.runId(), stepNo, instruction, output, STEP_SUCCEEDED, null, null, now));
        previousOutputs.add(output);
        if (lastStep) {
            settleAndMarkSucceeded(run, output, now);
        } else {
            run.advanceToStep(stepNo, now);
            runRepository.save(run);
        }
        return new StepOutcome(toView(run), !lastStep);
    }

    private PreparedRun replayOrConflict(
            SkillRunEntity existing, long versionId, String modelCode, String input) {
        if (existing.getSkillVersionId() != versionId
                || !existing.getModelCode().equals(modelCode)
                || !existing.getInputText().equals(input)) {
            throw idempotencyConflict();
        }
        return new ReadyRun(toView(existing));
    }

    private static ConflictException idempotencyConflict() {
        return new ConflictException(IDEMPOTENCY_CONFLICT_CODE, IDEMPOTENCY_CONFLICT_MESSAGE);
    }

    private String buildSystemPrompt(SkillManifest manifest, long versionId) {
        List<SkillResourceEntity> resources = resourceRepository.findBySkillVersionIdOrderByPathAscIdAsc(versionId);
        if (resources.isEmpty()) {
            return manifest.systemPrompt();
        }
        StringBuilder prompt = new StringBuilder(manifest.systemPrompt());
        prompt.append("\n\nSkill resources:\n");
        int remaining = MAX_RESOURCE_CONTEXT_CHARS;
        boolean truncated = false;
        for (SkillResourceEntity resource : resources) {
            String header = "\n--- Resource: " + resource.getPath() + " (" + resource.getContentType() + ") ---\n";
            if (header.length() > remaining) {
                truncated = true;
                break;
            }
            prompt.append(header);
            remaining -= header.length();
            String content = resource.getContent();
            if (content.length() + 1 <= remaining) {
                prompt.append(content).append('\n');
                remaining -= content.length() + 1;
            } else {
                prompt.append(content, 0, Math.min(content.length(), remaining));
                prompt.append("\n[truncated]\n");
                truncated = true;
                break;
            }
        }
        if (truncated) {
            prompt.append("\n[Additional skill resources were truncated.]\n");
        }
        return prompt.toString();
    }

    private static List<TextProviderMessage> singleStepMessages(ExecutionPlan plan) {
        return List.of(
                new TextProviderMessage("system", plan.systemPrompt()),
                new TextProviderMessage("user", appendInputValues(plan.input(), plan.inputValues())));
    }

    private static List<TextProviderMessage> stepMessages(
            ExecutionPlan plan, int stepNo, List<String> previousOutputs) {
        List<String> instructions = plan.manifest().stepInstructions();
        List<TextProviderMessage> messages = new ArrayList<>();
        messages.add(new TextProviderMessage("system", plan.systemPrompt()));
        StringBuilder firstUser = new StringBuilder("Skill input:\n").append(plan.input());
        if (!plan.inputValues().isEmpty()) {
            firstUser.append("\n\nProvided inputs:\n").append(formatInputValues(plan.inputValues()));
        }
        firstUser.append("\n\nStep 1 of ").append(instructions.size()).append(":\n").append(instructions.get(0));
        messages.add(new TextProviderMessage("user", firstUser.toString()));
        for (int index = 1; index < stepNo; index++) {
            messages.add(new TextProviderMessage("assistant", previousOutputs.get(index - 1)));
            messages.add(new TextProviderMessage(
                    "user",
                    "Step " + (index + 1) + " of " + instructions.size() + ":\n" + instructions.get(index)));
        }
        return messages;
    }

    private static String appendInputValues(String input, Map<String, String> inputValues) {
        if (inputValues.isEmpty()) {
            return input;
        }
        return input + "\n\nProvided inputs:\n" + formatInputValues(inputValues);
    }

    private static String formatInputValues(Map<String, String> inputValues) {
        StringBuilder formatted = new StringBuilder();
        for (Map.Entry<String, String> entry : inputValues.entrySet()) {
            formatted.append("- ").append(entry.getKey()).append(": ").append(entry.getValue()).append('\n');
        }
        return formatted.toString();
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

    private static TextProviderResult validateProviderResult(TextProviderResult result) {
        if (result == null || !StringUtils.hasText(result.content())) {
            throw new TextProviderException("PROVIDER_EMPTY_RESULT", "Text provider returned no content.");
        }
        if (result.content().length() > MAX_OUTPUT_LENGTH) {
            throw new TextProviderException(
                    "PROVIDER_RESPONSE_TOO_LONG", "Text provider response exceeds the allowed length.");
        }
        return result;
    }

    private String resolveApiKey(String envName) {
        if (!StringUtils.hasText(envName)) {
            return null;
        }
        return environment.getProperty(envName.trim());
    }

    private SkillRunView completeSuccess(long runId, String output) {
        SkillRunEntity run = runRepository.findByIdForUpdate(runId)
                .orElseThrow(() -> new IllegalStateException("Skill run disappeared: " + runId));
        if (!RUNNING_STATUS.equals(run.getStatus())) {
            return toView(run);
        }
        settleAndMarkSucceeded(run, output, clock.instant());
        return toView(run);
    }

    private void settleAndMarkSucceeded(SkillRunEntity run, String output, Instant now) {
        if (run.getUnitCost().signum() > 0) {
            billingService.settle(
                    run.getOwnerUserId(),
                    run.getId(),
                    run.getBillingTraceId(),
                    run.getUnitCost(),
                    run.getUnitCost(),
                    BILLING_BIZ_TYPE);
        }
        run.markSucceeded(output, run.getUnitCost(), now);
        runRepository.save(run);
    }

    private SkillRunView completeFailure(long runId, String errorCode, String errorMessage) {
        SkillRunEntity run = runRepository.findByIdForUpdate(runId)
                .orElseThrow(() -> new IllegalStateException("Skill run disappeared: " + runId));
        if (!RUNNING_STATUS.equals(run.getStatus())) {
            return toView(run);
        }
        failRunLocked(run, errorCode, errorMessage, clock.instant());
        return toView(run);
    }

    private SkillRunView completeStepFailure(
            long runId, int stepNo, String instruction, RuntimeException exception) {
        String errorCode = errorCode(exception);
        String errorMessage = safeErrorMessage(exception);
        LOG.warn(
                "Skill step failed runId={} step={} errorCode={} errorType={}",
                runId,
                stepNo,
                errorCode,
                exception.getClass().getSimpleName());
        return transactions.execute(status -> {
            SkillRunEntity run = runRepository.findByIdForUpdate(runId)
                    .orElseThrow(() -> new IllegalStateException("Skill run disappeared: " + runId));
            if (!RUNNING_STATUS.equals(run.getStatus())) {
                return toView(run);
            }
            Instant now = clock.instant();
            stepRepository.save(new SkillRunStepEntity(
                    runId, stepNo, instruction, null, STEP_FAILED, errorCode, errorMessage, now));
            failRunLocked(run, errorCode, errorMessage, now);
            return toView(run);
        });
    }

    private void failRunLocked(SkillRunEntity run, String errorCode, String errorMessage, Instant now) {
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
    }

    private SkillRunView completeWithFailure(long runId, RuntimeException exception) {
        String errorCode = errorCode(exception);
        String errorMessage = safeErrorMessage(exception);
        LOG.warn(
                "Skill execution failed runId={} errorCode={} errorType={}",
                runId,
                errorCode,
                exception.getClass().getSimpleName());
        return transactions.execute(status -> completeFailure(runId, errorCode, errorMessage));
    }

    private SkillRunView readRunView(long runId) {
        SkillRunEntity run = runRepository.findById(runId)
                .orElseThrow(() -> new IllegalStateException("Skill run disappeared: " + runId));
        return toView(run);
    }

    private static void requireRunAccess(SkillRunEntity run, LocalPrincipal actor) {
        if (!actor.isAdmin() && run.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException("SKILL_RUN_ACCESS_DENIED", "You do not have access to this skill run.");
        }
    }

    private SkillRunView toView(SkillRunEntity run) {
        Map<String, String> storedInputValues = readInputValues(run.getInputValuesJson());
        List<String> missingInputs = List.of();
        if (WAITING_INPUT_STATUS.equals(run.getStatus())) {
            SkillVersionEntity version = versionRepository.findById(run.getSkillVersionId())
                    .orElseThrow(() -> new IllegalStateException(
                            "Skill version disappeared: " + run.getSkillVersionId()));
            SkillManifest manifest = SkillManifest.parse(objectMapper, version.getManifestJson());
            missingInputs = manifest.missingInputs(storedInputValues);
        }
        List<SkillInputValue> inputValues = storedInputValues.entrySet().stream()
                .map(entry -> new SkillInputValue(entry.getKey(), entry.getValue()))
                .toList();
        List<SkillRunStepView> steps = stepRepository.findByRunIdOrderByStepNoAsc(run.getId()).stream()
                .map(SkillExecutionService::toStepView)
                .toList();
        return new SkillRunView(
                run.getId(),
                run.getSkillId(),
                run.getSkillVersionId(),
                run.getOwnerUserId(),
                run.getModelCode(),
                run.getClientRequestId(),
                run.getInputText(),
                run.getOutputText(),
                run.getStatus(),
                run.getBillingStatus(),
                run.getUnitCost(),
                run.getActualCost(),
                run.getErrorCode(),
                run.getErrorMessage(),
                run.getCreatedAt(),
                run.getUpdatedAt(),
                run.getCurrentStep(),
                run.getTotalSteps(),
                missingInputs,
                inputValues,
                steps);
    }

    private static SkillRunStepView toStepView(SkillRunStepEntity step) {
        return new SkillRunStepView(
                step.getId(),
                step.getStepNo(),
                step.getInstruction(),
                step.getOutputText(),
                step.getStatus(),
                step.getErrorCode(),
                step.getErrorMessage(),
                step.getCreatedAt(),
                step.getUpdatedAt());
    }

    private Map<String, String> readInputValues(String inputValuesJson) {
        if (!StringUtils.hasText(inputValuesJson)) {
            return Map.of();
        }
        try {
            LinkedHashMap<String, String> stored = objectMapper.readValue(
                    inputValuesJson, new TypeReference<LinkedHashMap<String, String>>() {});
            if (stored == null) {
                throw new IllegalStateException("Stored skill input values must be a JSON object.");
            }
            return Collections.unmodifiableMap(stored);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored skill input values are not valid JSON.", exception);
        }
    }

    private String serializeInputValues(Map<String, String> inputValues) {
        try {
            return objectMapper.writeValueAsString(inputValues);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Skill input values could not be serialized.", exception);
        }
    }

    private static Map<String, String> normalizeInputValues(List<SkillInputValue> inputValues) {
        if (inputValues == null || inputValues.isEmpty()) {
            return Map.of();
        }
        Map<String, String> normalized = new LinkedHashMap<>();
        for (SkillInputValue inputValue : inputValues) {
            normalized.put(inputValue.name().trim(), inputValue.value());
        }
        return Collections.unmodifiableMap(normalized);
    }

    private static String validateModelCode(String modelCode) {
        if (!StringUtils.hasText(modelCode) || modelCode.trim().length() > MAX_MODEL_CODE_LENGTH) {
            throw new ValidationException(
                    "INVALID_MODEL_CODE", "modelCode is required and must not exceed 128 characters.");
        }
        return modelCode.trim();
    }

    private static String validateInput(String input) {
        if (!StringUtils.hasText(input) || input.length() > MAX_INPUT_LENGTH) {
            throw new ValidationException(
                    "INVALID_SKILL_INPUT", "Skill input must be between 1 and 100000 characters.");
        }
        return input;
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
        return "SKILL_EXECUTION_FAILED";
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
        return "Skill execution failed.";
    }

    private sealed interface PreparedRun permits ReadyRun, ExecutionPlan {
    }

    private record ReadyRun(SkillRunView view) implements PreparedRun {
    }

    private record ExecutionPlan(
            long runId,
            TextModelSpec model,
            SkillManifest manifest,
            String systemPrompt,
            String input,
            Map<String, String> inputValues) implements PreparedRun {
        private ExecutionPlan {
            inputValues = Collections.unmodifiableMap(new LinkedHashMap<>(inputValues));
        }
    }

    private record StepOutcome(SkillRunView view, boolean continueExecution) {
    }
}
