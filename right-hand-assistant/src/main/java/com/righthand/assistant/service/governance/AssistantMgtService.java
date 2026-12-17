package com.righthand.assistant.service.governance;

import com.righthand.assistant.entity.run.AssistantRunEntity;
import com.righthand.assistant.entity.session.AssistantSessionEventEntity;
import com.righthand.assistant.repository.run.AssistantRunRepository;
import com.righthand.assistant.repository.session.AssistantSessionEventRepository;
import com.righthand.assistant.service.budget.AssistantBudgetService;
import com.righthand.assistant.service.input.AssistantInputService;
import com.righthand.assistant.service.session.AssistantAccessService;
import com.righthand.assistant.tool.AgentTool;
import com.righthand.assistant.tool.AgentToolRegistry;
import com.righthand.communal.page.PageResult;
import com.righthand.support.error.NotFoundException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;

@Service
public class AssistantMgtService {
    private final AssistantAccessService access;
    private final AssistantRunRepository runRepository;
    private final AssistantSessionEventRepository eventRepository;
    private final AgentToolRegistry toolRegistry;
    private final AssistantBudgetService budgetService;
    private final AssistantInputService inputService;

    public AssistantMgtService(
            AssistantAccessService access,
            AssistantRunRepository runRepository,
            AssistantSessionEventRepository eventRepository,
            AgentToolRegistry toolRegistry,
            AssistantBudgetService budgetService,
            AssistantInputService inputService) {
        this.access = access;
        this.runRepository = runRepository;
        this.eventRepository = eventRepository;
        this.toolRegistry = toolRegistry;
        this.budgetService = budgetService;
        this.inputService = inputService;
    }

    @Transactional(readOnly = true)
    public PageResult<MgtRunView> listRuns(
            String status, Long sessionId, Long ownerUserId, int page, int size) {
        AssistantAccessService.validatePage(page, size);
        String normalizedStatus = StringUtils.hasText(status) ? status.trim() : null;
        Page<AssistantRunEntity> runs = runRepository.search(
                normalizedStatus, sessionId, ownerUserId, PageRequest.of(page, size));
        return new PageResult<>(
                runs.getContent().stream().map(this::toRunView).toList(),
                page,
                size,
                runs.getTotalElements());
    }

    @Transactional(readOnly = true)
    public MgtRunDetailView getRun(long runId) {
        AssistantRunEntity run = runRepository.findById(runId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_RUN_NOT_FOUND", "Assistant run was not found."));
        List<MgtRunStepView> steps = eventRepository.findByRunIdOrderByIdAsc(runId).stream()
                .map(event -> new MgtRunStepView(
                        event.getId(),
                        event.getEventType(),
                        access.readJson(event.getPayloadJson()),
                        event.getCreatedAt()))
                .toList();
        return new MgtRunDetailView(toRunView(run), steps);
    }

    public PageResult<ToolView> toolCatalog(int page, int size) {
        AssistantAccessService.validatePage(page, size);
        List<AgentTool> all = toolRegistry.all();
        long total = all.size();
        int from = Math.min(page * size, all.size());
        int to = Math.min(from + size, all.size());
        List<ToolView> items = all.subList(from, to).stream()
                .map(tool -> new ToolView(tool.name(), tool.description(), tool.requiresApproval()))
                .toList();
        return new PageResult<>(items, page, size, total);
    }

    @Transactional(readOnly = true)
    public PageResult<AssistantBudgetService.BudgetDetailView> listBudgets(int page, int size) {
        return budgetService.listAll(page, size);
    }

    @Transactional(readOnly = true)
    public AssistantBudgetService.BudgetDetailView getBudget(long budgetId) {
        return budgetService.getById(budgetId);
    }

    @Transactional(readOnly = true)
    public PageResult<AssistantInputService.InputRequestView> listInputs(
            String status, Long runId, Long ownerUserId, int page, int size) {
        return inputService.listAll(status, runId, ownerUserId, page, size);
    }

    @Transactional(readOnly = true)
    public AssistantInputService.InputRequestView getInput(long inputId) {
        return inputService.getForMgt(inputId);
    }

    private MgtRunView toRunView(AssistantRunEntity run) {
        return new MgtRunView(
                run.getId(),
                run.getSessionId(),
                run.getOwnerUserId(),
                run.getUserMessageId(),
                run.getAssistantMessageId(),
                run.getModelCode(),
                run.getKind(),
                run.getStatus(),
                run.getBillingStatus(),
                run.getUnitCost(),
                run.getActualCost(),
                run.getErrorCode(),
                run.getErrorMessage(),
                access.readJson(run.getPlanJson()),
                run.getIterationCount(),
                run.getMaxSteps(),
                run.getCreatedAt(),
                run.getUpdatedAt());
    }

    public record MgtRunView(
            long id,
            long sessionId,
            long ownerUserId,
            long userMessageId,
            Long assistantMessageId,
            String modelCode,
            String kind,
            String status,
            String billingStatus,
            BigDecimal unitCost,
            BigDecimal actualCost,
            String errorCode,
            String errorMessage,
            JsonNode plan,
            int iterationCount,
            int maxSteps,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record MgtRunStepView(long id, String eventType, JsonNode payload, Instant createdAt) {
    }

    public record MgtRunDetailView(MgtRunView run, List<MgtRunStepView> steps) {
    }

    public record ToolView(String name, String description, boolean requiresApproval) {
    }
}
