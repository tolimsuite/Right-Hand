package cn.tolim.righthand.task.approval;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.approval.ApprovalStatus;
import cn.tolim.righthand.domain.approval.OperationApproval;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.identity.PermissionCodes;
import cn.tolim.righthand.domain.notification.NotificationDraft;
import cn.tolim.righthand.domain.notification.NotificationPublisher;
import cn.tolim.righthand.domain.notification.NotificationType;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.task.error.TaskErrorCode;
import cn.tolim.righthand.task.worker.ApprovalOperationsHash;

import java.time.Clock;
import java.util.List;

public final class ApprovalService {

    private static final String OPERATIONS = "operations";
    private static final String REF_TASK = "task";

    private final TaskRepository taskRepository;
    private final ApprovalRepository approvalRepository;
    private final Clock clock;
    private final NotificationPublisher notificationPublisher;

    public ApprovalService(TaskRepository taskRepository, ApprovalRepository approvalRepository, Clock clock) {
        this(taskRepository, approvalRepository, clock, NotificationPublisher.none());
    }

    public ApprovalService(TaskRepository taskRepository, ApprovalRepository approvalRepository, Clock clock,
                           NotificationPublisher notificationPublisher) {
        this.taskRepository = Validate.notNull(taskRepository, "taskRepository");
        this.approvalRepository = Validate.notNull(approvalRepository, "approvalRepository");
        this.clock = Validate.notNull(clock, "clock");
        this.notificationPublisher = Validate.notNull(notificationPublisher, "notificationPublisher");
    }

    public OperationApproval create(Id taskId, List<Operation> operations) {
        Validate.notNull(taskId, "taskId");
        List<Operation> batch = List.copyOf(Validate.notNull(operations, OPERATIONS));
        // An approval without operations would let a decider finish a task while applying nothing.
        Validate.isTrue(!batch.isEmpty(), CommunalErrorCode.INVALID_ARGUMENT, OPERATIONS);
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new BizException(TaskErrorCode.TASK_NOT_FOUND, taskId.value()));
        for (Operation operation : batch) {
            // Operations of another task or canvas must never ride on this task's approval.
            Validate.isTrue(taskId.equals(operation.taskId()), CommunalErrorCode.INVALID_ARGUMENT, OPERATIONS);
            Validate.isTrue(task.canvasId().equals(operation.target().canvasId()),
                    CommunalErrorCode.INVALID_ARGUMENT, OPERATIONS);
        }
        if (task.status() != TaskStatus.RUNNING) {
            throw new BizException(TaskErrorCode.APPROVAL_CONFLICT, task.status().code());
        }
        if (approvalRepository.findPendingByTask(taskId).isPresent()) {
            throw new BizException(TaskErrorCode.APPROVAL_CONFLICT, taskId.value());
        }
        OperationApproval approval = new OperationApproval(Id.generate(), taskId, ApprovalOperationsHash.of(batch),
                batch, ApprovalStatus.PENDING, clock.instant(), null, null);
        approvalRepository.save(approval);
        notificationPublisher.notifyPermission(PermissionCodes.APPROVAL_ADMIN, new NotificationDraft(
                NotificationType.APPROVAL_REQUESTED, "Approval requested",
                "Task " + taskId.value() + " is waiting for an approval decision", REF_TASK, taskId.value()));
        return approval;
    }
}
