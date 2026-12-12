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

    private final TaskRepository taskRepository;
    private final ApprovalRepository approvalRepository;
    private final CanvasOperationApplier operationApplier;
    private final BillingGateway billingGateway;
    private final TaskProgressPublisher progressPublisher;

    public ApprovalExecutionService(TaskRepository taskRepository, ApprovalRepository approvalRepository,
                                    CanvasOperationApplier operationApplier, BillingGateway billingGateway,
                                    TaskProgressPublisher progressPublisher) {
        this.taskRepository = Validate.notNull(taskRepository, "taskRepository");
        this.approvalRepository = Validate.notNull(approvalRepository, "approvalRepository");
        this.operationApplier = Validate.notNull(operationApplier, "operationApplier");
        this.billingGateway = Validate.notNull(billingGateway, "billingGateway");
        this.progressPublisher = Validate.notNull(progressPublisher, "progressPublisher");
    }

    public OperationApproval approve(Id approvalId, String decidedBy) {
        OperationApproval approval = claim(approvalId, ApprovalStatus.APPROVED, decidedBy);
        Task task = requireRunningTask(approval.taskId());
        operationApplier.apply(approval.operations());
        taskRepository.save(task.withStatus(TaskStatus.SUCCEEDED));
        billingGateway.settle(task.taskId(), estimateOf(task));
        progressPublisher.result(task.taskId(), approval.operations());
        progressPublisher.status(task.taskId(), TaskStatus.SUCCEEDED);
        return approval;
    }

    public OperationApproval reject(Id approvalId, String decidedBy) {
        OperationApproval approval = claim(approvalId, ApprovalStatus.REJECTED, decidedBy);
        Task task = requireRunningTask(approval.taskId());
        TaskFailure failure = new TaskFailure(REJECTED_CODE, "rejected by " + decidedBy);
        taskRepository.save(task.fail(failure));
        // The worker holds the reservation while the approval is pending; only the rejection gives it back.
        billingGateway.release(task.taskId());
        progressPublisher.error(task.taskId(), failure.code(), failure.message());
        progressPublisher.status(task.taskId(), TaskStatus.FAILED);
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

    private OperationApproval claim(Id approvalId, ApprovalStatus decision, String decidedBy) {
        Validate.notNull(approvalId, "approvalId");
        Validate.notBlank(decidedBy, "decidedBy");
        if (approvalRepository.decide(approvalId, decision, decidedBy)) {
            return approvalRepository.findById(approvalId)
                    .orElseThrow(() -> new BizException(CommunalErrorCode.INTERNAL_ERROR, approvalId.value()));
        }
        if (approvalRepository.findById(approvalId).isEmpty()) {
            throw new BizException(CommunalErrorCode.NOT_FOUND, approvalId.value());
        }
        throw new BizException(TaskErrorCode.APPROVAL_CONFLICT, approvalId.value());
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
