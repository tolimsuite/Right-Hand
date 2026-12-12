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

import java.util.Set;
import cn.tolim.righthand.task.error.TaskErrorCode;

public final class TaskCancellationService {

    // right-hand-task may not depend on right-hand-agent, so its stable wire codes are matched instead.
    private static final Set<String> UNREACHABLE_AGENT_CODES = Set.of("AGENT_5002", "AGENT_5003");

    private final TaskRepository repository;
    private final AgentGateway agentGateway;
    private final BillingGateway billingGateway;
    private final TaskProgressPublisher progressPublisher;
    private final ApprovalRepository approvalRepository;

    public TaskCancellationService(TaskRepository repository, AgentGateway agentGateway,
                                   BillingGateway billingGateway, TaskProgressPublisher progressPublisher,
                                   ApprovalRepository approvalRepository) {
        this.repository = Validate.notNull(repository, "repository");
        this.agentGateway = Validate.notNull(agentGateway, "agentGateway");
        this.billingGateway = Validate.notNull(billingGateway, "billingGateway");
        this.progressPublisher = Validate.notNull(progressPublisher, "progressPublisher");
        this.approvalRepository = Validate.notNull(approvalRepository, "approvalRepository");
    }

    public Task cancel(Id taskId) {
        return cancel(taskId, false);
    }

    public Task cancel(Id taskId, boolean forfeit) {
        Validate.notNull(taskId, "taskId");
        Task task = repository.findById(taskId)
                .orElseThrow(() -> new BizException(TaskErrorCode.TASK_NOT_FOUND, taskId.value()));
        if (task.status() == TaskStatus.CANCELLED) {
            return task;
        }
        if (task.status() == TaskStatus.SUCCEEDED || task.status() == TaskStatus.FAILED) {
            throw new BizException(TaskErrorCode.CANCEL_CONFLICT, task.status().code());
        }
        requestAgentCancellation(taskId);
        Task cancelled = task.withStatus(TaskStatus.CANCELLED);
        repository.save(cancelled);
        if (forfeit) {
            billingGateway.forfeit(taskId);
        } else {
            billingGateway.release(taskId);
        }
        // A parked approval must not outlive its task; the release above already returned the reservation.
        approvalRepository.cancelPendingByTask(taskId);
        progressPublisher.status(taskId, TaskStatus.CANCELLED);
        return cancelled;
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
}
