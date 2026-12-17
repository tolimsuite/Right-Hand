package com.righthand.assistant.service.budget;

import com.righthand.assistant.entity.budget.AssistantBudgetEntity;
import com.righthand.assistant.entity.run.AssistantRunEntity;
import com.righthand.assistant.entity.session.AssistantSessionEntity;
import com.righthand.assistant.repository.budget.AssistantBudgetRepository;
import com.righthand.assistant.repository.run.AssistantRunRepository;
import com.righthand.assistant.service.session.AssistantAccessService;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AssistantBudgetService {
    private static final List<String> ACTIVE_RUN_STATUSES =
            List.of("RUNNING", "WAITING_APPROVAL", "PAUSED", "WAITING_INPUT");
    private static final String SUCCEEDED_STATUS = "SUCCEEDED";

    private final AssistantAccessService access;
    private final AssistantBudgetRepository budgetRepository;
    private final AssistantRunRepository runRepository;
    private final Clock clock;

    public AssistantBudgetService(
            AssistantAccessService access,
            AssistantBudgetRepository budgetRepository,
            AssistantRunRepository runRepository,
            Clock clock) {
        this.access = access;
        this.budgetRepository = budgetRepository;
        this.runRepository = runRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public BudgetDetailView detail(long sessionId, LocalPrincipal actor) {
        AssistantSessionEntity session = access.requireSession(sessionId, actor);
        AssistantBudgetEntity budget = budgetRepository.findBySessionId(sessionId).orElse(null);
        return toView(sessionId, session.getOwnerUserId(), budget, summarize(sessionId));
    }

    @Transactional
    public BudgetDetailView revise(
            long sessionId,
            BigDecimal requestedMaxTotalCost,
            BigDecimal requestedMaxRunCost,
            Long expectedRevision,
            LocalPrincipal actor) {
        AssistantSessionEntity session = access.requireSessionForUpdate(sessionId, actor);
        BigDecimal maxTotalCost = normalizeLimit(requestedMaxTotalCost, "maxTotalCost");
        BigDecimal maxRunCost = normalizeLimit(requestedMaxRunCost, "maxRunCost");
        if (maxTotalCost == null && maxRunCost == null) {
            throw new ValidationException(
                    "INVALID_BUDGET_LIMIT", "At least one of maxTotalCost or maxRunCost is required.");
        }
        AssistantBudgetEntity budget = budgetRepository.findBySessionIdForUpdate(sessionId).orElse(null);
        long currentRevision = budget == null ? 0L : budget.getRevision();
        if (expectedRevision != null && expectedRevision != currentRevision) {
            throw new ConflictException(
                    "ASSISTANT_BUDGET_REVISION_CONFLICT",
                    "The assistant budget was changed by another request.");
        }
        Instant now = clock.instant();
        if (budget == null) {
            budget = new AssistantBudgetEntity(
                    sessionId, session.getOwnerUserId(), maxTotalCost, maxRunCost, now);
        } else {
            budget.revise(maxTotalCost, maxRunCost, now);
        }
        budget = budgetRepository.save(budget);
        access.recordEvent(
                session,
                null,
                "BUDGET_REVISED",
                Map.of(
                        "budgetId", budget.getId(),
                        "maxTotalCost", maxTotalCost == null ? "NONE" : maxTotalCost.toPlainString(),
                        "maxRunCost", maxRunCost == null ? "NONE" : maxRunCost.toPlainString(),
                        "revision", budget.getRevision()));
        return toView(sessionId, session.getOwnerUserId(), budget, summarize(sessionId));
    }

    public void assertRunAllowed(long sessionId, long ownerUserId, BigDecimal nextRunCost) {
        AssistantBudgetEntity budget = budgetRepository.findBySessionId(sessionId).orElse(null);
        if (budget == null) {
            return;
        }
        BigDecimal runCost = nextRunCost == null ? BigDecimal.ZERO : nextRunCost;
        if (budget.getMaxRunCost() != null && runCost.compareTo(budget.getMaxRunCost()) > 0) {
            throw new ConflictException(
                    "ASSISTANT_BUDGET_EXCEEDED",
                    "The assistant run exceeds the per-run budget for this session.");
        }
        if (budget.getMaxTotalCost() != null) {
            CostSummary summary = summarize(sessionId);
            if (summary.spent().add(runCost).compareTo(budget.getMaxTotalCost()) > 0) {
                throw new ConflictException(
                        "ASSISTANT_BUDGET_EXCEEDED",
                        "The assistant run exceeds the session budget.");
            }
        }
    }

    @Transactional(readOnly = true)
    public PageResult<BudgetDetailView> listAll(int page, int size) {
        AssistantAccessService.validatePage(page, size);
        Page<AssistantBudgetEntity> budgets =
                budgetRepository.findAllByOrderByUpdatedAtDescIdDesc(PageRequest.of(page, size));
        List<BudgetDetailView> items = budgets.getContent().stream()
                .map(budget -> toView(
                        budget.getSessionId(),
                        budget.getOwnerUserId(),
                        budget,
                        summarize(budget.getSessionId())))
                .toList();
        return new PageResult<>(items, page, size, budgets.getTotalElements());
    }

    @Transactional(readOnly = true)
    public BudgetDetailView getById(long budgetId) {
        AssistantBudgetEntity budget = budgetRepository.findById(budgetId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_BUDGET_NOT_FOUND", "Assistant budget was not found."));
        return toView(
                budget.getSessionId(),
                budget.getOwnerUserId(),
                budget,
                summarize(budget.getSessionId()));
    }

    private CostSummary summarize(long sessionId) {
        List<AssistantRunEntity> runs = runRepository.findBySessionId(sessionId);
        BigDecimal committed = BigDecimal.ZERO.setScale(4);
        BigDecimal reserved = BigDecimal.ZERO.setScale(4);
        long activeRuns = 0L;
        for (AssistantRunEntity run : runs) {
            if (SUCCEEDED_STATUS.equals(run.getStatus())) {
                committed = committed.add(run.getActualCost());
            } else if (ACTIVE_RUN_STATUSES.contains(run.getStatus())) {
                reserved = reserved.add(run.getUnitCost());
                activeRuns++;
            }
        }
        return new CostSummary(committed, reserved, runs.size(), activeRuns);
    }

    private static BudgetDetailView toView(
            long sessionId,
            long ownerUserId,
            AssistantBudgetEntity budget,
            CostSummary summary) {
        BigDecimal spent = summary.committed().add(summary.reserved());
        BigDecimal remaining = budget == null || budget.getMaxTotalCost() == null
                ? null
                : budget.getMaxTotalCost().subtract(spent);
        boolean exceeded = budget != null
                && budget.getMaxTotalCost() != null
                && spent.compareTo(budget.getMaxTotalCost()) > 0;
        return new BudgetDetailView(
                budget == null ? null : budget.getId(),
                sessionId,
                ownerUserId,
                budget == null ? null : budget.getMaxTotalCost(),
                budget == null ? null : budget.getMaxRunCost(),
                budget == null ? 0L : budget.getRevision(),
                summary.committed(),
                summary.reserved(),
                spent,
                remaining,
                summary.runCount(),
                summary.activeRunCount(),
                exceeded,
                budget == null ? null : budget.getCreatedAt(),
                budget == null ? null : budget.getUpdatedAt());
    }

    private static BigDecimal normalizeLimit(BigDecimal value, String field) {
        if (value == null) {
            return null;
        }
        if (value.signum() < 0) {
            throw new ValidationException(
                    "INVALID_BUDGET_LIMIT", field + " must not be negative.");
        }
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    private record CostSummary(
            BigDecimal committed, BigDecimal reserved, long runCount, long activeRunCount) {
        private BigDecimal spent() {
            return committed.add(reserved);
        }
    }

    public record BudgetDetailView(
            Long id,
            long sessionId,
            long ownerUserId,
            BigDecimal maxTotalCost,
            BigDecimal maxRunCost,
            long revision,
            BigDecimal committedCost,
            BigDecimal reservedCost,
            BigDecimal spentCost,
            BigDecimal remainingCost,
            long runCount,
            long activeRunCount,
            boolean exceeded,
            Instant createdAt,
            Instant updatedAt) {
    }
}
