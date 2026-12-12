package cn.tolim.righthand.task.approval;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.approval.ApprovalStatus;
import cn.tolim.righthand.domain.approval.OperationApproval;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.identity.PermissionCodes;
import cn.tolim.righthand.domain.notification.NotificationDraft;
import cn.tolim.righthand.domain.notification.NotificationPublisher;
import cn.tolim.righthand.domain.notification.NotificationType;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskFailure;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.task.error.TaskErrorCode;

public final class ApprovalExecutionService {

    private static final String ESTIMATED_COST = "estimatedCost";
    private static final String CURRENCY = "currency";
    private static final String DEFAULT_CURRENCY = "CNY";
    private static final String REJECTED_CODE = "APPROVAL_REJECTED";
    private static final String REF_TASK = "task";
    private static final TaskFailure APPLY_FAILED = new TaskFailure("APPROVAL_APPLY_FAILED",
            "Approved operations could not be applied");

    private final TaskRepository taskRepository;
    private final ApprovalRepository approvalRepository;
    private final CanvasOperationApplier operationApplier;
    private final BillingGateway billingGateway;
    private final TaskProgressPublisher progressPublisher;
    private final NotificationPublisher notificationPublisher;

    public ApprovalExecutionService(TaskRepository taskRepository, ApprovalRepository approvalRepository,
                                    CanvasOperationApplier operationApplier, BillingGateway billingGateway,
                                    TaskProgressPublisher progressPublisher) {
        this(taskRepository, approvalRepository, operationApplier, billingGateway, progressPublisher,
                NotificationPublisher.none());
    }

    public ApprovalExecutionService(TaskRepository taskRepository, ApprovalRepository approvalRepository,
                                    CanvasOperationApplier operationApplier, BillingGateway billingGateway,
                                    TaskProgressPublisher progressPublisher,
                                    NotificationPublisher notificationPublisher) {
        this.taskRepository = Validate.notNull(taskRepository, "taskRepository");
        this.approvalRepository = Validate.notNull(approvalRepository, "approvalRepository");
        this.operationApplier = Validate.notNull(operationApplier, "operationApplier");
        this.billingGateway = Validate.notNull(billingGateway, "billingGateway");
        this.progressPublisher = Validate.notNull(progressPublisher, "progressPublisher");
        this.notificationPublisher = Validate.notNull(notificationPublisher, "notificationPublisher");
    }

    public OperationApproval approve(Id approvalId, String decidedBy) {
        OperationApproval pending = requirePending(approvalId, decidedBy);
        Task task = requireRunningTask(pending.taskId());
        OperationApproval approval = claim(pending.approvalId(), ApprovalStatus.APPROVED, decidedBy);
        task = requireRunningTask(approval.taskId());
        try {
            operationApplier.apply(approval.operations());
        } catch (RuntimeException failure) {
            // The decision is spent, so an unappliable batch must end the task instead of leaving it RUNNING.
            failUnapplied(task);
            throw failure;
        }
        taskRepository.save(task.withStatus(TaskStatus.SUCCEEDED));
        billingGateway.settle(task.taskId(), estimateOf(task));
        progressPublisher.result(task.taskId(), approval.operations());
        progressPublisher.status(task.taskId(), TaskStatus.SUCCEEDED);
        notifyDecision(approval, "approved", decidedBy);
        return approval;
    }

    public OperationApproval reject(Id approvalId, String decidedBy) {
        OperationApproval pending = requirePending(approvalId, decidedBy);
        Task task = requireRunningTask(pending.taskId());
        OperationApproval approval = claim(pending.approvalId(), ApprovalStatus.REJECTED, decidedBy);
        task = requireRunningTask(approval.taskId());
        TaskFailure failure = new TaskFailure(REJECTED_CODE, "rejected by " + decidedBy);
        taskRepository.save(task.fail(failure));
        // The worker holds the reservation while the approval is pending; only the rejection gives it back.
        billingGateway.release(task.taskId());
        progressPublisher.error(task.taskId(), failure.code(), failure.message());
        progressPublisher.status(task.taskId(), TaskStatus.FAILED);
        notifyDecision(approval, "rejected", decidedBy);
        return approval;
    }

    public static Money estimateOf(Task task) {
        Money estimate;
        try {
            String amount = String.valueOf(Validate.notNull(task.options().get(ESTIMATED_COST), ESTIMATED_COST));
            String currency = String.valueOf(task.options().getOrDefault(CURRENCY, DEFAULT_CURRENCY));
            estimate = Money.of(amount, currency);
        } catch (BizException exception) {
            throw new BizException(TaskErrorCode.INVALID_ESTIMATE, exception);
        }
        Validate.isTrue(!estimate.isNegative(), TaskErrorCode.INVALID_ESTIMATE);
        return estimate;
    }

    private OperationApproval requirePending(Id approvalId, String decidedBy) {
        Validate.notNull(approvalId, "approvalId");
        Validate.notBlank(decidedBy, "decidedBy");
        OperationApproval approval = approvalRepository.findById(approvalId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, approvalId.value()));
        if (approval.status() != ApprovalStatus.PENDING) {
            // An already decided approval must not consume another decision nor restart its task work.
            throw new BizException(TaskErrorCode.APPROVAL_CONFLICT, approval.status().name());
        }
        return approval;
    }

    private OperationApproval claim(Id approvalId, ApprovalStatus decision, String decidedBy) {
        if (!approvalRepository.decide(approvalId, decision, decidedBy)) {
            throw new BizException(TaskErrorCode.APPROVAL_CONFLICT, approvalId.value());
        }
        return approvalRepository.findById(approvalId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.INTERNAL_ERROR, approvalId.value()));
    }

    private void failUnapplied(Task task) {
        taskRepository.save(task.fail(APPLY_FAILED));
        billingGateway.release(task.taskId());
        progressPublisher.error(task.taskId(), APPLY_FAILED.code(), APPLY_FAILED.message());
        progressPublisher.status(task.taskId(), TaskStatus.FAILED);
    }

    private void notifyDecision(OperationApproval approval, String outcome, String decidedBy) {
        notificationPublisher.notifyPermission(PermissionCodes.APPROVAL_ADMIN, new NotificationDraft(
                NotificationType.APPROVAL_DECIDED, "Approval " + outcome,
                "Task " + approval.taskId().value() + " approval was " + outcome + " by " + decidedBy,
                REF_TASK, approval.taskId().value()));
    }

    private Task requireRunningTask(Id taskId) {
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new BizException(TaskErrorCode.TASK_NOT_FOUND, taskId.value()));
        if (task.status() != TaskStatus.RUNNING) {
            throw new BizException(TaskErrorCode.APPROVAL_CONFLICT, task.status().code());
        }
        return task;
    }
}
