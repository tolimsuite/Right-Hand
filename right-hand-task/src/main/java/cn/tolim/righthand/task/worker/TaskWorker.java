package cn.tolim.righthand.task.worker;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.retry.BackoffPolicy;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.approval.ApprovalStatus;
import cn.tolim.righthand.domain.approval.OperationApproval;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.SystemActor;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentGateway;
import cn.tolim.righthand.domain.task.AgentRunResult;
import cn.tolim.righthand.domain.task.CheckpointArtifact;
import cn.tolim.righthand.domain.task.DelayedTaskScheduler;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskCheckpoint;
import cn.tolim.righthand.domain.task.TaskFailure;
import cn.tolim.righthand.domain.task.TaskMessage;
import cn.tolim.righthand.domain.task.TaskQueue;
import cn.tolim.righthand.domain.task.TaskRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import cn.tolim.righthand.task.media.MediaTaskService;
import cn.tolim.righthand.task.approval.ApprovalExecutionService;

// Ported from Toonflow (MIT), apps/server/src/utils/media/tasks.ts
public final class TaskWorker {

    private static final String REQUIRE_APPROVAL = "requireApproval";
    private static final String ARTIFACT_MEDIA_TYPE = "application/octet-stream";
    private static final String AGENT_STARTED_STAGE = "stage=agent-started";
    private static final String AGENT_COMPLETED_STAGE = "stage=agent-completed";
    // Agent runs report no trustworthy completion ratio, so the stage message carries the progress.
    private static final double STAGE_PERCENT = 0.0;
    private static final TaskFailure AGENT_FAILURE = new TaskFailure("AGENT_FAILED", "Agent run failed");
    private static final TaskFailure ATTEMPTS_EXHAUSTED = new TaskFailure("ATTEMPTS_EXHAUSTED",
            "Retry attempts exhausted");

    private final TaskQueue queue;
    private final TaskRepository repository;
    private final AgentGateway agentGateway;
    private final CanvasOperationApplier operationApplier;
    private final TaskProgressPublisher progressPublisher;
    private final BillingGateway billingGateway;
    private final AssetRepository assetRepository;
    private final ApprovalRepository approvalRepository;
    private final MediaTaskService mediaTaskService;
    private final BackoffPolicy backoffPolicy;
    private final DelayedTaskScheduler scheduler;
    private final int maxAttempts;
    private TransactionOperations transactions;

    public TaskWorker(TaskQueue queue, TaskRepository repository, AgentGateway agentGateway,
                      CanvasOperationApplier operationApplier, TaskProgressPublisher progressPublisher,
                      BillingGateway billingGateway, AssetRepository assetRepository,
                      ApprovalRepository approvalRepository, MediaTaskService mediaTaskService,
                      BackoffPolicy backoffPolicy, DelayedTaskScheduler scheduler, int maxAttempts) {
        this.queue = Validate.notNull(queue, "queue");
        this.repository = Validate.notNull(repository, "repository");
        this.agentGateway = Validate.notNull(agentGateway, "agentGateway");
        this.operationApplier = Validate.notNull(operationApplier, "operationApplier");
        this.progressPublisher = Validate.notNull(progressPublisher, "progressPublisher");
        this.billingGateway = Validate.notNull(billingGateway, "billingGateway");
        this.assetRepository = Validate.notNull(assetRepository, "assetRepository");
        this.approvalRepository = Validate.notNull(approvalRepository, "approvalRepository");
        this.mediaTaskService = Validate.notNull(mediaTaskService, "mediaTaskService");
        this.backoffPolicy = Validate.notNull(backoffPolicy, "backoffPolicy");
        this.scheduler = Validate.notNull(scheduler, "scheduler");
        this.maxAttempts = Validate.range(maxAttempts, "maxAttempts", 1, Integer.MAX_VALUE);
    }

    @Autowired
    public void useTransactions(PlatformTransactionManager transactionManager) {
        this.transactions = new TransactionTemplate(Validate.notNull(transactionManager, "transactionManager"));
    }

    public Optional<TaskWorkerOutcome> runOnce() {
        Optional<TaskMessage> polled = queue.poll();
        if (polled.isEmpty()) {
            return Optional.empty();
        }
        TaskMessage message = polled.get();
        Optional<Task> found = repository.findById(message.taskId());
        if (found.isEmpty() || isTerminal(found.get().status())) {
            queue.acknowledge(message);
            return Optional.empty();
        }
        Task task = found.get();
        if (approvalRepository.findPendingByTask(task.taskId()).isPresent()) {
            // Re-running a parked task would park a second approval for the same operations.
            restoreParked(task);
            queue.acknowledge(message);
            return Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.APPROVAL_PENDING, task.taskId(), null));
        }
        if (task.status() == TaskStatus.RETRYING && task.attemptCount() >= maxAttempts) {
            // Recovery can requeue a task interrupted on its last attempt; the budget must not grow.
            return Optional.of(failExhausted(task, message));
        }
        Money estimate = ApprovalExecutionService.estimateOf(task);
        // Reserve once per task; a retry reuses the open reservation instead of reserving again.
        if (task.attemptCount() == 0) {
            try {
                billingGateway.reserve(task.taskId(), estimate, TaskRequestHash.of(task));
            } catch (BizException failure) {
                // A rejected reservation never succeeds on redelivery, so the task fails instead of looping.
                return Optional.of(failReservation(task, failure, message));
            }
        }
        if (MediaTaskService.isMediaTask(task)) {
            // Media tasks never reach the agent: the provider call, artifact registration and settlement stay in one service.
            TaskWorkerOutcome mediaOutcome = mediaTaskService.executeMedia(task);
            queue.acknowledge(message);
            return Optional.of(mediaOutcome);
        }
        // A redelivered RUNNING task resumes the attempt it lost; only a fresh delivery transitions the status.
        task = task.status() == TaskStatus.RUNNING ? task.withAttempt() : task.withAttempt()
                .withStatus(TaskStatus.RUNNING);
        repository.save(task);
        progressPublisher.status(task.taskId(), TaskStatus.RUNNING);
        progressPublisher.progress(task.taskId(), STAGE_PERCENT, AGENT_STARTED_STAGE);
        AgentRunResult result = runAgent(task);
        if (isCancelled(task.taskId())) {
            // A cancellation that lands mid-run wins; the canceller already released the reservation and published.
            queue.acknowledge(message);
            return Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.CANCELLED, task.taskId(), null));
        }
        progressPublisher.progress(task.taskId(), STAGE_PERCENT, AGENT_COMPLETED_STAGE);
        if (result.succeeded()) {
            if (requiresApproval(task)) {
                return Optional.of(parkForApproval(task, result, message));
            }
            return Optional.of(succeed(task, result, estimate, message));
        }
        return Optional.of(fail(task, result, message));
    }

    private boolean isCancelled(Id taskId) {
        return repository.findById(taskId)
                .map(current -> current.status() == TaskStatus.CANCELLED)
                .orElse(false);
    }

    private void restoreParked(Task task) {
        if (task.status() != TaskStatus.RETRYING) {
            return;
        }
        // Stale recovery turned the parked task into RETRYING; the pending approval owns the task again.
        repository.save(task.withStatus(TaskStatus.RUNNING));
        progressPublisher.status(task.taskId(), TaskStatus.RUNNING);
    }

    private TaskWorkerOutcome failExhausted(Task task, TaskMessage message) {
        Task failed = task.withStatus(TaskStatus.RUNNING).fail(ATTEMPTS_EXHAUSTED);
        repository.save(failed);
        billingGateway.release(task.taskId());
        progressPublisher.error(task.taskId(), ATTEMPTS_EXHAUSTED.code(), ATTEMPTS_EXHAUSTED.message());
        progressPublisher.status(task.taskId(), TaskStatus.FAILED);
        queue.acknowledge(message);
        return new TaskWorkerOutcome(TaskWorkerOutcome.State.FAILED, task.taskId(), null);
    }

    private TaskWorkerOutcome failReservation(Task task, BizException failure, TaskMessage message) {
        Task failed = task.withStatus(TaskStatus.RUNNING).fail(new TaskFailure(failure.code(), failure.getMessage()));
        repository.save(failed);
        // Nothing was reserved, so no release is owed and none is attempted.
        progressPublisher.error(task.taskId(), failed.failure().code(), failed.failure().message());
        progressPublisher.status(task.taskId(), TaskStatus.FAILED);
        queue.acknowledge(message);
        return new TaskWorkerOutcome(TaskWorkerOutcome.State.FAILED, task.taskId(), null);
    }

    private AgentRunResult runAgent(Task task) {
        try {
            return agentGateway.runStreaming(task, task.checkpoint(),
                    (channel, delta) -> progressPublisher.delta(task.taskId(), channel, delta));
        } catch (RuntimeException exception) {
            return AgentRunResult.failed(AGENT_FAILURE, task.checkpoint());
        }
    }

    private TaskWorkerOutcome parkForApproval(Task task, AgentRunResult result, TaskMessage message) {
        List<Operation> operations = result.operations();
        OperationApproval approval = new OperationApproval(Id.generate(), task.taskId(),
                ApprovalOperationsHash.of(operations), operations, ApprovalStatus.PENDING, Instant.now(), null, null);
        approvalRepository.save(approval);
        // The task stays RUNNING and keeps its reservation until a reviewer approves or rejects it.
        queue.acknowledge(message);
        return new TaskWorkerOutcome(TaskWorkerOutcome.State.APPROVAL_PENDING, task.taskId(), null);
    }

    private static boolean requiresApproval(Task task) {
        Object value = task.options().get(REQUIRE_APPROVAL);
        if (value instanceof Boolean flag) {
            return flag;
        }
        return value != null && "true".equalsIgnoreCase(String.valueOf(value).strip());
    }

    private TaskWorkerOutcome succeed(Task task, AgentRunResult result, Money estimate, TaskMessage message) {
        Task finished = task.withCheckpoint(result.checkpoint()).withStatus(TaskStatus.SUCCEEDED);
        // Apply, the terminal transition and the settlement commit together; a redelivery then replays receipts.
        boolean completed = transactions().execute(status -> {
            operationApplier.apply(result.operations(), SystemActor.TASK_WORKER);
            if (!repository.completeIfRunning(finished)) {
                // A cancellation that landed after the run keeps the canvas untouched.
                status.setRollbackOnly();
                return false;
            }
            registerArtifacts(finished, result.checkpoint());
            // Settlement is idempotent per task, so a replayed success cannot charge twice.
            billingGateway.settle(task.taskId(), estimate);
            return true;
        });
        if (!completed) {
            queue.acknowledge(message);
            return new TaskWorkerOutcome(TaskWorkerOutcome.State.CANCELLED, task.taskId(), null);
        }
        progressPublisher.result(task.taskId(), result.operations());
        progressPublisher.status(task.taskId(), TaskStatus.SUCCEEDED);
        queue.acknowledge(message);
        return new TaskWorkerOutcome(TaskWorkerOutcome.State.SUCCEEDED, task.taskId(), null);
    }

    private TransactionOperations transactions() {
        if (transactions == null) {
            throw new IllegalStateException("TaskWorker requires a PlatformTransactionManager");
        }
        return transactions;
    }

    private void registerArtifacts(Task task, TaskCheckpoint checkpoint) {
        if (checkpoint == null) {
            return;
        }
        // Toonflow persists checkpoint files as task assets; known uri+sha256 pairs are skipped so a redelivery stays idempotent.
        List<MediaAsset> registered = assetRepository.findByTask(task.taskId());
        for (CheckpointArtifact artifact : checkpoint.artifacts()) {
            boolean known = registered.stream().anyMatch(asset -> asset.uri().equals(artifact.uri())
                    && artifact.sha256().equals(asset.sha256()));
            if (known) {
                continue;
            }
            assetRepository.save(new MediaAsset(Id.generate(), task.taskId(), task.canvasId(), artifact.uri(),
                    ARTIFACT_MEDIA_TYPE, artifact.sizeBytes() == null ? 0L : artifact.sizeBytes(), null, null, null,
                    artifact.sha256(), Instant.now()));
        }
    }

    private TaskWorkerOutcome fail(Task task, AgentRunResult result, TaskMessage message) {
        TaskFailure failure = result.failure();
        if (task.attemptCount() < maxAttempts) {
            // A retry keeps the reservation: the provider outcome is unknown, so the charge stays held.
            Duration delay = backoffPolicy.delay(task.attemptCount());
            Task retrying = task.withCheckpoint(result.checkpoint()).withStatus(TaskStatus.RETRYING);
            repository.save(retrying);
            // The backoff is honoured by a delayed schedule; RetryPromoter re-enqueues the task once it is due.
            scheduler.schedule(task.taskId(), delay);
            queue.acknowledge(message);
            progressPublisher.status(task.taskId(), TaskStatus.RETRYING);
            return new TaskWorkerOutcome(TaskWorkerOutcome.State.RETRY_SCHEDULED, task.taskId(), delay);
        }
        Task failed = task.withCheckpoint(result.checkpoint()).fail(failure);
        repository.save(failed);
        // Only a terminal failure releases the reservation.
        billingGateway.release(task.taskId());
        progressPublisher.error(task.taskId(), failure.code(), failure.message());
        progressPublisher.status(task.taskId(), TaskStatus.FAILED);
        queue.acknowledge(message);
        return new TaskWorkerOutcome(TaskWorkerOutcome.State.FAILED, task.taskId(), null);
    }

    private static boolean isTerminal(TaskStatus status) {
        return status == TaskStatus.SUCCEEDED || status == TaskStatus.FAILED || status == TaskStatus.CANCELLED;
    }
}
