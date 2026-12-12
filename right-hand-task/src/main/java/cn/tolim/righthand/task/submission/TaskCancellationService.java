package cn.tolim.righthand.task.submission;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentGateway;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;
import java.util.Set;
import cn.tolim.righthand.task.error.TaskErrorCode;

public final class TaskCancellationService {

    private static final Logger LOG = LoggerFactory.getLogger(TaskCancellationService.class);

    // right-hand-task may not depend on right-hand-agent, so its stable wire codes are matched instead.
    private static final Set<String> UNREACHABLE_AGENT_CODES = Set.of("AGENT_5002", "AGENT_5003");
    // right-hand-task may not depend on right-hand-ops, so its stable reservation wire code is matched instead.
    private static final String RESERVATION_MISSING_CODE = "OPS_6002";

    private final TaskRepository repository;
    private final AgentGateway agentGateway;
    private final BillingGateway billingGateway;
    private final TaskProgressPublisher progressPublisher;
    private final ApprovalRepository approvalRepository;
    private TransactionOperations transactions;

    public TaskCancellationService(TaskRepository repository, AgentGateway agentGateway,
                                   BillingGateway billingGateway, TaskProgressPublisher progressPublisher,
                                   ApprovalRepository approvalRepository) {
        this.repository = Validate.notNull(repository, "repository");
        this.agentGateway = Validate.notNull(agentGateway, "agentGateway");
        this.billingGateway = Validate.notNull(billingGateway, "billingGateway");
        this.progressPublisher = Validate.notNull(progressPublisher, "progressPublisher");
        this.approvalRepository = Validate.notNull(approvalRepository, "approvalRepository");
    }

    @Autowired
    public void useTransactions(PlatformTransactionManager transactionManager) {
        this.transactions = new TransactionTemplate(Validate.notNull(transactionManager, "transactionManager"));
    }

    public Task cancel(Id taskId) {
        return cancel(taskId, false);
    }

    public Task cancel(Id taskId, boolean forfeit) {
        Validate.notNull(taskId, "taskId");
        Task task = requireTask(taskId);
        if (task.status() == TaskStatus.CANCELLED) {
            return task;
        }
        if (task.status() == TaskStatus.SUCCEEDED || task.status() == TaskStatus.FAILED) {
            throw new BizException(TaskErrorCode.CANCEL_CONFLICT, task.status().code());
        }
        // The remote stop stays outside the transaction; the local transition below is conditional.
        requestAgentCancellation(taskId);
        Optional<Task> cancelled = transactions().execute(status -> settleCancellation(task, forfeit));
        if (cancelled.isEmpty()) {
            return requireTask(taskId);
        }
        progressPublisher.status(taskId, TaskStatus.CANCELLED);
        return cancelled.get();
    }

    private Optional<Task> settleCancellation(Task task, boolean forfeit) {
        if (!repository.cancelIfActive(task.taskId())) {
            Task current = requireTask(task.taskId());
            if (current.status() == TaskStatus.CANCELLED) {
                // A concurrent cancellation already owns the transition and its ledger movement.
                return Optional.empty();
            }
            throw new BizException(TaskErrorCode.CANCEL_CONFLICT, current.status().code());
        }
        releaseLedger(task.taskId(), forfeit);
        // A parked approval must not outlive its task; the release above already returned the reservation.
        approvalRepository.cancelPendingByTask(task.taskId());
        return Optional.of(task.withStatus(TaskStatus.CANCELLED));
    }

    private void releaseLedger(Id taskId, boolean forfeit) {
        try {
            if (forfeit) {
                billingGateway.forfeit(taskId);
            } else {
                billingGateway.release(taskId);
            }
        } catch (BizException exception) {
            if (!RESERVATION_MISSING_CODE.equals(exception.code())) {
                throw exception;
            }
            // A settled or never reserved ledger has no open reservation left to return.
            LOG.info("Skipping ledger movement for cancelled task taskId={} reason=reservation_missing", taskId.value());
        }
    }

    private Task requireTask(Id taskId) {
        return repository.findById(taskId)
                .orElseThrow(() -> new BizException(TaskErrorCode.TASK_NOT_FOUND, taskId.value()));
    }

    private void requestAgentCancellation(Id taskId) {
        try {
            agentGateway.cancel(taskId);
        } catch (BizException exception) {
            if (!UNREACHABLE_AGENT_CODES.contains(exception.code())) {
                throw exception;
            }
            // An unreachable Python plane must not block the local cancellation that already owns the outcome.
        }
    }

    private TransactionOperations transactions() {
        if (transactions == null) {
            throw new IllegalStateException("TaskCancellationService requires a PlatformTransactionManager");
        }
        return transactions;
    }
}
