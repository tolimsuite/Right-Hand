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
import cn.tolim.righthand.domain.canvas.SystemActor;
import cn.tolim.righthand.domain.identity.PermissionCodes;
import cn.tolim.righthand.domain.notification.NotificationDraft;
import cn.tolim.righthand.domain.notification.NotificationPublisher;
import cn.tolim.righthand.domain.notification.NotificationType;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskFailure;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.task.error.TaskErrorCode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

public final class ApprovalExecutionService {

    private static final String ESTIMATED_COST = "estimatedCost";
    private static final String CURRENCY = "currency";
    private static final String DEFAULT_CURRENCY = "CNY";
    private static final String REJECTED_CODE = "APPROVAL_REJECTED";
    private static final String REF_TASK = "task";

    private final TaskRepository taskRepository;
    private final ApprovalRepository approvalRepository;
    private final CanvasOperationApplier operationApplier;
    private final BillingGateway billingGateway;
    private final TaskProgressPublisher progressPublisher;
    private final NotificationPublisher notificationPublisher;
    private TransactionOperations transactions;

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

    @Autowired
    public void useTransactions(PlatformTransactionManager transactionManager) {
        this.transactions = new TransactionTemplate(Validate.notNull(transactionManager, "transactionManager"));
    }

    public OperationApproval approve(Id approvalId, String decidedBy) {
        // The decision claim, the canvas writes and the settlement commit together; a failure leaves the task running.
        OperationApproval approval = transactions().execute(status -> {
            OperationApproval pending = requirePending(approvalId, decidedBy);
            Task task = requireRunningTask(pending.taskId());
            OperationApproval claimed = claim(pending.approvalId(), ApprovalStatus.APPROVED, decidedBy);
            task = requireRunningTask(claimed.taskId());
            operationApplier.apply(claimed.operations(), SystemActor.TASK_WORKER);
            if (!taskRepository.completeIfRunning(task.withStatus(TaskStatus.SUCCEEDED))) {
                throw new BizException(TaskErrorCode.APPROVAL_CONFLICT, task.taskId().value());
            }
            billingGateway.settle(task.taskId(), estimateOf(task));
            notifyDecision(claimed, "approved", decidedBy);
            return claimed;
        });
        progressPublisher.result(approval.taskId(), approval.operations());
        progressPublisher.status(approval.taskId(), TaskStatus.SUCCEEDED);
        return approval;
    }

    public OperationApproval reject(Id approvalId, String decidedBy) {
        TaskFailure failure = new TaskFailure(REJECTED_CODE, "rejected by " + decidedBy);
        OperationApproval approval = transactions().execute(status -> {
            OperationApproval pending = requirePending(approvalId, decidedBy);
            Task task = requireRunningTask(pending.taskId());
            OperationApproval claimed = claim(pending.approvalId(), ApprovalStatus.REJECTED, decidedBy);
            task = requireRunningTask(claimed.taskId());
            if (!taskRepository.completeIfRunning(task.fail(failure))) {
                throw new BizException(TaskErrorCode.APPROVAL_CONFLICT, task.taskId().value());
            }
            // The worker holds the reservation while the approval is pending; only the rejection gives it back.
            billingGateway.release(task.taskId());
            notifyDecision(claimed, "rejected", decidedBy);
            return claimed;
        });
        progressPublisher.error(approval.taskId(), failure.code(), failure.message());
        progressPublisher.status(approval.taskId(), TaskStatus.FAILED);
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

    private void notifyDecision(OperationApproval approval, String outcome, String decidedBy) {
        notificationPublisher.notifyPermission(PermissionCodes.APPROVAL_ADMIN, new NotificationDraft(
                NotificationType.APPROVAL_DECIDED, "Approval " + outcome,
                "Task " + approval.taskId().value() + " approval was " + outcome + " by " + decidedBy,
                REF_TASK, approval.taskId().value()));
    }

    private TransactionOperations transactions() {
        if (transactions == null) {
            throw new IllegalStateException("ApprovalExecutionService requires a PlatformTransactionManager");
        }
        return transactions;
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
