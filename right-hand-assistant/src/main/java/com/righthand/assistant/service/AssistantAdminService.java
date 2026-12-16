package com.righthand.assistant.service;

import com.righthand.assistant.infrastructure.persistence.AssistantRunEntity;
import com.righthand.assistant.infrastructure.persistence.AssistantRunRepository;
import com.righthand.assistant.infrastructure.persistence.AssistantSessionEventEntity;
import com.righthand.assistant.infrastructure.persistence.AssistantSessionEventRepository;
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
public class AssistantAdminService {
    private final AssistantAccessService access;
    private final AssistantRunRepository runRepository;
    private final AssistantSessionEventRepository eventRepository;
    private final AgentToolRegistry toolRegistry;
    private final AssistantBudgetService budgetService;
    private final AssistantInputService inputService;

    public AssistantAdminService(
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
    public PageResult<AdminRunView> listRuns(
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
    public AdminRunDetailView getRun(long runId) {
        AssistantRunEntity run = runRepository.findById(runId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_RUN_NOT_FOUND", "Assistant run was not found."));
        List<AdminRunStepView> steps = eventRepository.findByRunIdOrderByIdAsc(runId).stream()
                .map(event -> new AdminRunStepView(
                        event.getId(),
                        event.getEventType(),
                        access.readJson(event.getPayloadJson()),
                        event.getCreatedAt()))
                .toList();
        return new AdminRunDetailView(toRunView(run), steps);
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
        return inputService.getForAdmin(inputId);
    }

    private AdminRunView toRunView(AssistantRunEntity run) {
        return new AdminRunView(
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

    public record AdminRunView(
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

    public record AdminRunStepView(long id, String eventType, JsonNode payload, Instant createdAt) {
    }

    public record AdminRunDetailView(AdminRunView run, List<AdminRunStepView> steps) {
    }

    public record ToolView(String name, String description, boolean requiresApproval) {
    }
}
