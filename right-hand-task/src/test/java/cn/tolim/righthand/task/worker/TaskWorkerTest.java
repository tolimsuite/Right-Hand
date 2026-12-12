package cn.tolim.righthand.task.worker;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.retry.FixedBackoff;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.approval.ApprovalSearchCriteria;
import cn.tolim.righthand.domain.approval.ApprovalStatus;
import cn.tolim.righthand.domain.approval.OperationApproval;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.canvas.ApplyResult;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationTarget;
import cn.tolim.righthand.domain.channel.AsyncChannelGateway;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelGateway;
import cn.tolim.righthand.domain.channel.ChannelModel;
import cn.tolim.righthand.domain.channel.ChannelRepository;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelResponse;
import cn.tolim.righthand.domain.channel.ChannelTaskState;
import cn.tolim.righthand.domain.channel.ChannelUsage;
import cn.tolim.righthand.domain.channel.GenerationArtifact;
import cn.tolim.righthand.domain.memory.MemoryKernelGateway;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentDeltaChannel;
import cn.tolim.righthand.domain.task.AgentDeltaListener;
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
import cn.tolim.righthand.domain.task.TaskSearchCriteria;
import cn.tolim.righthand.domain.task.TaskStatusSummary;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.tolim.righthand.task.media.MediaTaskService;
import cn.tolim.righthand.task.media.ModelAdmissionLimiter;
import cn.tolim.righthand.task.media.ProviderPollingService;
import cn.tolim.righthand.task.media.RecordingChannelInvocationRepository;
import cn.tolim.righthand.task.error.TaskErrorCode;

class TaskWorkerTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final String SHA = "a".repeat(64);

    private final RecordingQueue queue = new RecordingQueue();
    private final RecordingScheduler scheduler = new RecordingScheduler();
    private final RecordingTransactionManager transactionManager = new RecordingTransactionManager();
    private final InMemoryTaskRepository repository = new InMemoryTaskRepository();
    private final RecordingApplier applier = new RecordingApplier();
    private final RecordingPublisher publisher = new RecordingPublisher();
    private final RecordingBilling billing = new RecordingBilling();
    private final RecordingAssetRepository assets = new RecordingAssetRepository();
    private final RecordingApprovalRepository approvals = new RecordingApprovalRepository();
    private final RecordingChannelRepository channels = new RecordingChannelRepository();
    private final RecordingChannelGateway channelGateway = new RecordingChannelGateway();
    private final RecordingChannelInvocationRepository invocations = new RecordingChannelInvocationRepository();

    @Test
    void returnsEmptyWhenQueueIsEmpty() {
        TaskWorker worker = worker(agentNeverCalled(), 3);

        assertTrue(worker.runOnce().isEmpty());
        assertEquals(List.of(), queue.acknowledged);
        assertEquals(List.of(), billing.reserved);
    }

    @Test
    void completesTaskAndSettlesEstimatedCost() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("receipt-1", taskId);
        queue.deliver(message);
        Task pending = task(taskId, TaskStatus.PENDING, null, 0, Map.of("estimatedCost", "0.10"));
        repository.put(pending);
        Operation operation = operation(taskId);
        TaskCheckpoint checkpoint = checkpoint();
        AtomicReference<TaskCheckpoint> resumedFrom = new AtomicReference<>();
        TaskWorker worker = worker(agent((running, resume) -> {
            resumedFrom.set(resume);
            assertEquals(1, running.attemptCount());
            assertEquals(TaskStatus.RUNNING, running.status());
            return AgentRunResult.succeeded(List.of(operation), checkpoint, false);
        }), 3);

        Optional<TaskWorkerOutcome> outcome = worker.runOnce();

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.SUCCEEDED, taskId, null)), outcome);
        Task saved = repository.get(taskId);
        assertEquals(TaskStatus.SUCCEEDED, saved.status());
        assertEquals(1, saved.attemptCount());
        assertEquals(checkpoint, saved.checkpoint());
        assertEquals("openai", saved.providerId());
        assertEquals("gpt-image-1", saved.modelId());
        assertNull(resumedFrom.get());
        assertEquals(List.of(List.of(operation)), applier.batches);
        assertEquals(List.of(Money.of("0.10", "CNY")), billing.reserved);
        assertEquals(List.of(TaskRequestHash.of(pending)), billing.requestHashes);
        assertEquals(List.of(Money.of("0.10", "CNY")), billing.settled);
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(TaskStatus.RUNNING, TaskStatus.SUCCEEDED), publisher.statuses);
        assertEquals(List.of(List.of(operation)), publisher.results);
        assertEquals(List.of(), publisher.errors);
        assertEquals(List.of(message), queue.acknowledged);
        assertEquals(List.of(), queue.enqueued);
        MediaAsset asset = singleAsset();
        assertEquals(taskId, asset.taskId());
        assertEquals(pending.canvasId(), asset.canvasId());
        assertEquals("file:///a.png", asset.uri());
        assertEquals(SHA, asset.sha256());
        assertEquals(10L, asset.sizeBytes());
        assertEquals("application/octet-stream", asset.mediaType());
    }

    @Test
    void completesReplayedResultWithConfiguredCurrency() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("receipt-2", taskId);
        queue.deliver(message);
        repository.put(task(taskId, TaskStatus.PENDING, null, 0,
                Map.of("estimatedCost", "1.5", "currency", "usd")));
        TaskWorker worker = worker(agent((running, resume) -> AgentRunResult.succeeded(List.of(), null, true)), 2);

        Optional<TaskWorkerOutcome> outcome = worker.runOnce();

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.SUCCEEDED, taskId, null)), outcome);
        Task saved = repository.get(taskId);
        assertEquals(TaskStatus.SUCCEEDED, saved.status());
        assertNull(saved.checkpoint());
        assertEquals(List.of(), assets.saved);
        assertEquals(List.of(Money.of("1.50", "USD")), billing.reserved);
        assertEquals(List.of(Money.of("1.50", "USD")), billing.settled);
        assertEquals(1, publisher.results.size());
        assertTrue(publisher.results.get(0).isEmpty());
        assertEquals(List.of(message), queue.acknowledged);
    }

    @Test
    void publishesCoarseAgentStageProgress() {
        Id taskId = Id.generate();
        queue.deliver(new TaskMessage("receipt-stage", taskId));
        repository.put(task(taskId, TaskStatus.PENDING, null, 0, Map.of("estimatedCost", "0.10")));
        TaskWorker worker = worker(agent((running, resume) ->
                AgentRunResult.succeeded(List.of(), null, false)), 2);

        worker.runOnce();

        assertEquals(List.of("0.0:stage=agent-started", "0.0:stage=agent-completed"), publisher.progresses);
    }

    @Test
    void replaysAnAlreadyAppliedBatchWhenTheMessageIsRedeliveredAfterACrash() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("receipt-crash", taskId);
        queue.deliver(message);
        repository.put(task(taskId, TaskStatus.PENDING, null, 0, Map.of("estimatedCost", "0.10")));
        Operation operation = operation(taskId);
        TaskWorker worker = worker(agent((running, resume) ->
                AgentRunResult.succeeded(List.of(operation), checkpoint(), false)), 3);
        // The completion write is where the process dies after the canvas batch and its receipts were applied.
        repository.failNextSucceededSave();

        assertThrows(BizException.class, worker::runOnce);
        assertEquals(1, applier.batches.size());
        assertEquals(List.of(), billing.settled);
        assertEquals(TaskStatus.RUNNING, repository.get(taskId).status());
        assertEquals(1, transactionManager.rolledBack());
        assertEquals(List.of(), queue.acknowledged);

        queue.deliver(message);
        Optional<TaskWorkerOutcome> outcome = worker.runOnce();

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.SUCCEEDED, taskId, null)), outcome);
        assertEquals(List.of(false, true), applier.replayed);
        assertEquals(List.of(Money.of("0.10", "CNY")), billing.settled);
        assertEquals(TaskStatus.SUCCEEDED, repository.get(taskId).status());
        assertEquals(List.of(message), queue.acknowledged);
    }

    @Test
    void keepsTheCanvasUntouchedWhenACancellationWinsTheCompletionRace() {
        Id taskId = Id.generate();
        queue.deliver(new TaskMessage("receipt-race", taskId));
        repository.put(task(taskId, TaskStatus.PENDING, null, 0, Map.of("estimatedCost", "0.10")));
        TaskWorker worker = worker(agent((running, resume) ->
                AgentRunResult.succeeded(List.of(operation(taskId)), null, false)), 2);
        applier.duringApply = () -> repository.put(task(taskId, TaskStatus.CANCELLED, null, 1,
                Map.of("estimatedCost", "0.10")));

        Optional<TaskWorkerOutcome> outcome = worker.runOnce();

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.CANCELLED, taskId, null)), outcome);
        assertEquals(TaskStatus.CANCELLED, repository.get(taskId).status());
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of(), publisher.results);
        assertEquals(List.of(TaskStatus.RUNNING), publisher.statuses);
        assertEquals(1, transactionManager.rolledBack());
    }

    @Test
    void skipsArtifactsThatAreAlreadyRegisteredForTheTask() {
        Id taskId = Id.generate();
        queue.deliver(new TaskMessage("receipt-12", taskId));
        repository.put(task(taskId, TaskStatus.PENDING, null, 0, Map.of("estimatedCost", "0.10")));
        assets.put(new MediaAsset(Id.generate(), taskId, Id.generate(), "file:///a.png",
                "application/octet-stream", 10L, null, null, null, SHA, CREATED_AT));
        TaskWorker worker = worker(agent((running, resume) ->
                AgentRunResult.succeeded(List.of(), checkpoint(), false)), 2);

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.SUCCEEDED, taskId, null)),
                worker.runOnce());

        assertEquals(List.of(), assets.saved);
    }

    @Test
    void registersUnreportedArtifactSizesAsZero() {
        Id taskId = Id.generate();
        queue.deliver(new TaskMessage("receipt-13", taskId));
        repository.put(task(taskId, TaskStatus.PENDING, null, 0, Map.of("estimatedCost", "0.10")));
        TaskCheckpoint checkpoint = new TaskCheckpoint(List.of("provider-1"),
                List.of(new CheckpointArtifact("file:///a.png", SHA, null)), "resume-1", CREATED_AT);
        TaskWorker worker = worker(agent((running, resume) ->
                AgentRunResult.succeeded(List.of(), checkpoint, false)), 2);

        worker.runOnce();

        assertEquals(0L, singleAsset().sizeBytes());
    }

    @Test
    void requeuesTaskWhenAttemptsRemain() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("receipt-3", taskId);
        TaskCheckpoint existing = checkpoint();
        queue.deliver(message);
        repository.put(task(taskId, TaskStatus.RETRYING, existing, 1,
                Map.of("estimatedCost", "0.20", "currency", "USD")));
        AtomicReference<TaskCheckpoint> resumedFrom = new AtomicReference<>();
        TaskFailure failure = new TaskFailure("AGENT_TIMEOUT", "agent timed out");
        TaskWorker worker = worker(agent((running, resume) -> {
            resumedFrom.set(resume);
            assertEquals(2, running.attemptCount());
            return AgentRunResult.failed(failure, existing);
        }), 3);

        Optional<TaskWorkerOutcome> outcome = worker.runOnce();

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.RETRY_SCHEDULED, taskId,
                Duration.ofSeconds(30))), outcome);
        Task saved = repository.get(taskId);
        assertEquals(TaskStatus.RETRYING, saved.status());
        assertEquals(2, saved.attemptCount());
        assertEquals(existing, saved.checkpoint());
        assertNull(saved.failure());
        assertEquals("openai", saved.providerId());
        assertEquals("gpt-image-1", saved.modelId());
        assertEquals(existing, resumedFrom.get());
        assertEquals(List.of(taskId + "@PT30S"), scheduler.describeScheduled());
        assertEquals(List.of(), queue.enqueued);
        assertEquals(List.of(message), queue.acknowledged);
        assertEquals(List.of(TaskStatus.RUNNING, TaskStatus.RETRYING), publisher.statuses);
        assertEquals(List.of(), publisher.errors);
        assertEquals(List.of(), billing.reserved);
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(), assets.saved);
    }

    @Test
    void holdsTheReservationAcrossRetriesAndReleasesOnlyOnTerminalFailure() {
        Id taskId = Id.generate();
        TaskMessage first = new TaskMessage("receipt-8", taskId);
        TaskMessage second = new TaskMessage("receipt-9", taskId);
        TaskFailure failure = new TaskFailure("AGENT_TIMEOUT", "agent timed out");
        queue.deliver(first);
        repository.put(task(taskId, TaskStatus.PENDING, null, 0, Map.of("estimatedCost", "0.10")));
        TaskWorker worker = worker(agent((running, resume) -> AgentRunResult.failed(failure, null)), 2);

        Optional<TaskWorkerOutcome> retried = worker.runOnce();

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.RETRY_SCHEDULED, taskId,
                Duration.ofSeconds(30))), retried);
        assertEquals(List.of(taskId + "@PT30S"), scheduler.describeScheduled());
        assertEquals(List.of(), queue.enqueued);
        assertEquals(List.of(Money.of("0.10", "CNY")), billing.reserved);
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of(), billing.released);

        queue.deliver(second);
        Optional<TaskWorkerOutcome> failed = worker.runOnce();

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.FAILED, taskId, null)), failed);
        assertEquals(TaskStatus.FAILED, repository.get(taskId).status());
        assertEquals(List.of(Money.of("0.10", "CNY")), billing.reserved);
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of(taskId), billing.released);
        assertEquals(List.of(), assets.saved);
    }

    @Test
    void doesNotSettleAgainWhenASucceededTaskIsRedelivered() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("receipt-10", taskId);
        queue.deliver(message);
        repository.put(task(taskId, TaskStatus.PENDING, null, 0, Map.of("estimatedCost", "0.10")));
        TaskWorker worker = worker(agent((running, resume) ->
                AgentRunResult.succeeded(List.of(), null, true)), 2);

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.SUCCEEDED, taskId, null)),
                worker.runOnce());
        queue.deliver(new TaskMessage("receipt-11", taskId));
        assertTrue(worker.runOnce().isEmpty());

        assertEquals(List.of(Money.of("0.10", "CNY")), billing.settled);
        assertEquals(List.of(Money.of("0.10", "CNY")), billing.reserved);
        assertEquals(List.of(), billing.released);
    }

    @Test
    void failsTaskAndReleasesReservationWhenAttemptsAreExhausted() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("receipt-4", taskId);
        queue.deliver(message);
        repository.put(task(taskId, TaskStatus.PENDING, null, 0, Map.of("estimatedCost", "0.10")));
        TaskFailure failure = new TaskFailure("AGENT_REJECTED", "prompt rejected");
        TaskCheckpoint checkpoint = checkpoint();
        TaskWorker worker = worker(agent((running, resume) -> AgentRunResult.failed(failure, checkpoint)), 1);

        Optional<TaskWorkerOutcome> outcome = worker.runOnce();

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.FAILED, taskId, null)), outcome);
        Task saved = repository.get(taskId);
        assertEquals(TaskStatus.FAILED, saved.status());
        assertEquals(1, saved.attemptCount());
        assertEquals(failure, saved.failure());
        assertEquals(checkpoint, saved.checkpoint());
        assertEquals(List.of(taskId), billing.released);
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of("AGENT_REJECTED:prompt rejected"), publisher.errors);
        assertEquals(List.of(TaskStatus.RUNNING, TaskStatus.FAILED), publisher.statuses);
        assertEquals(List.of(), queue.enqueued);
        assertEquals(List.of(message), queue.acknowledged);
        assertEquals(List.of(), assets.saved);
    }

    @Test
    void recordsAgentCrashesAsFailuresWithASafeMessage() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("receipt-5", taskId);
        queue.deliver(message);
        repository.put(task(taskId, TaskStatus.PENDING, null, 0, Map.of("estimatedCost", "0.10")));
        TaskWorker worker = worker(agent((running, resume) -> {
            throw new IllegalStateException("connection reset by peer");
        }), 1);

        Optional<TaskWorkerOutcome> outcome = worker.runOnce();

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.FAILED, taskId, null)), outcome);
        Task saved = repository.get(taskId);
        assertEquals(TaskStatus.FAILED, saved.status());
        assertEquals(new TaskFailure("AGENT_FAILED", "Agent run failed"), saved.failure());
        assertEquals(List.of("AGENT_FAILED:Agent run failed"), publisher.errors);
        assertEquals(List.of(taskId), billing.released);
        assertEquals(List.of(message), queue.acknowledged);
    }

    @Test
    void acknowledgesMessagesForUnknownTasks() {
        TaskMessage message = new TaskMessage("receipt-6", Id.generate());
        queue.deliver(message);
        TaskWorker worker = worker(agentNeverCalled(), 3);

        assertTrue(worker.runOnce().isEmpty());
        assertEquals(List.of(message), queue.acknowledged);
        assertEquals(List.of(), billing.reserved);
        assertEquals(List.of(), publisher.statuses);
    }

    @Test
    void acknowledgesMessagesForTerminalTasks() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("receipt-7", taskId);
        queue.deliver(message);
        Task succeeded = new Task(taskId, Id.generate(), 1, "prompt", "openai", "gpt-image-1",
                Map.of("estimatedCost", "0.10"), TaskStatus.SUCCEEDED, null, null, 1, CREATED_AT);
        repository.put(succeeded);
        TaskWorker worker = worker(agentNeverCalled(), 3);

        assertTrue(worker.runOnce().isEmpty());
        assertEquals(List.of(message), queue.acknowledged);
        assertEquals(List.of(), billing.reserved);
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of(), billing.released);
        assertEquals(succeeded, repository.get(taskId));
    }

    @Test
    void stopsAfterARunWhenTheTaskWasCancelledMidRun() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("receipt-14", taskId);
        queue.deliver(message);
        repository.put(task(taskId, TaskStatus.PENDING, null, 0, Map.of("estimatedCost", "0.10")));
        Operation operation = operation(taskId);
        TaskWorker worker = worker(agent((running, resume) -> {
            repository.put(running.withStatus(TaskStatus.CANCELLED));
            return AgentRunResult.succeeded(List.of(operation), checkpoint(), false);
        }), 3);

        Optional<TaskWorkerOutcome> outcome = worker.runOnce();

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.CANCELLED, taskId, null)), outcome);
        assertEquals(TaskStatus.CANCELLED, repository.get(taskId).status());
        assertEquals(List.of(), applier.batches);
        assertEquals(List.of(Money.of("0.10", "CNY")), billing.reserved);
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(TaskStatus.RUNNING), publisher.statuses);
        assertEquals(List.of(), publisher.results);
        assertEquals(List.of(), publisher.errors);
        assertEquals(List.of(), scheduler.describeScheduled());
        assertEquals(List.of(message), queue.acknowledged);
        assertEquals(List.of(), assets.saved);
    }

    @Test
    void doesNotRetryWhenTheTaskWasCancelledMidRun() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("receipt-15", taskId);
        queue.deliver(message);
        repository.put(task(taskId, TaskStatus.PENDING, null, 0, Map.of("estimatedCost", "0.10")));
        TaskFailure failure = new TaskFailure("AGENT_TIMEOUT", "agent timed out");
        TaskWorker worker = worker(agent((running, resume) -> {
            repository.put(running.withStatus(TaskStatus.CANCELLED));
            return AgentRunResult.failed(failure, null);
        }), 3);

        Optional<TaskWorkerOutcome> outcome = worker.runOnce();

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.CANCELLED, taskId, null)), outcome);
        assertEquals(TaskStatus.CANCELLED, repository.get(taskId).status());
        assertNull(repository.get(taskId).failure());
        assertEquals(List.of(), scheduler.describeScheduled());
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(TaskStatus.RUNNING), publisher.statuses);
        assertEquals(List.of(), publisher.errors);
        assertEquals(List.of(message), queue.acknowledged);
    }

    @Test
    void acknowledgesMessagesForCancelledTasks() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("receipt-16", taskId);
        queue.deliver(message);
        repository.put(task(taskId, TaskStatus.CANCELLED, null, 1, Map.of("estimatedCost", "0.10")));
        TaskWorker worker = worker(agentNeverCalled(), 3);

        assertTrue(worker.runOnce().isEmpty());
        assertEquals(List.of(message), queue.acknowledged);
        assertEquals(List.of(), billing.reserved);
        assertEquals(List.of(), publisher.statuses);
        assertEquals(TaskStatus.CANCELLED, repository.get(taskId).status());
    }

    @Test
    void parksAPendingApprovalAfterASuccessfulRunWhenApprovalIsRequired() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("receipt-17", taskId);
        queue.deliver(message);
        repository.put(task(taskId, TaskStatus.PENDING, null, 0,
                Map.of("estimatedCost", "0.10", "requireApproval", true)));
        Operation operation = operation(taskId);
        TaskWorker worker = worker(agent((running, resume) ->
                AgentRunResult.succeeded(List.of(operation), checkpoint(), false)), 3);

        Optional<TaskWorkerOutcome> outcome = worker.runOnce();

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.APPROVAL_PENDING, taskId, null)),
                outcome);
        assertEquals(1, approvals.saved.size());
        OperationApproval approval = approvals.saved.get(0);
        assertEquals(ApprovalStatus.PENDING, approval.status());
        assertEquals(taskId, approval.taskId());
        assertEquals(ApprovalOperationsHash.of(List.of(operation)), approval.operationsHash());
        assertEquals(List.of(operation), approval.operations());
        assertNull(approval.decidedAt());
        assertNull(approval.decidedBy());
        assertEquals(TaskStatus.RUNNING, repository.get(taskId).status());
        assertEquals(List.of(), applier.batches);
        assertEquals(List.of(Money.of("0.10", "CNY")), billing.reserved);
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(TaskStatus.RUNNING), publisher.statuses);
        assertEquals(List.of(), publisher.results);
        assertEquals(List.of(), publisher.errors);
        assertEquals(List.of(message), queue.acknowledged);
        assertEquals(List.of(), assets.saved);
    }

    @Test
    void readsRequireApprovalFromItsStringForm() {
        Id taskId = Id.generate();
        queue.deliver(new TaskMessage("receipt-18", taskId));
        repository.put(task(taskId, TaskStatus.PENDING, null, 0,
                Map.of("estimatedCost", "0.10", "requireApproval", "true")));
        TaskWorker worker = worker(agent((running, resume) ->
                AgentRunResult.succeeded(List.of(operation(taskId)), null, false)), 2);

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.APPROVAL_PENDING, taskId, null)),
                worker.runOnce());
        assertEquals(1, approvals.saved.size());
    }

    @Test
    void completesNormallyWhenRequireApprovalIsFalse() {
        Id taskId = Id.generate();
        queue.deliver(new TaskMessage("receipt-19", taskId));
        repository.put(task(taskId, TaskStatus.PENDING, null, 0,
                Map.of("estimatedCost", "0.10", "requireApproval", false)));
        TaskWorker worker = worker(agent((running, resume) ->
                AgentRunResult.succeeded(List.of(), null, false)), 2);

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.SUCCEEDED, taskId, null)),
                worker.runOnce());
        assertEquals(List.of(), approvals.saved);
        assertEquals(List.of(Money.of("0.10", "CNY")), billing.settled);
    }

    @Test
    void completesNormallyWhenTheStringRequireApprovalFlagIsFalse() {
        Id taskId = Id.generate();
        queue.deliver(new TaskMessage("receipt-20", taskId));
        repository.put(task(taskId, TaskStatus.PENDING, null, 0,
                Map.of("estimatedCost", "0.10", "requireApproval", "false")));
        TaskWorker worker = worker(agent((running, resume) ->
                AgentRunResult.succeeded(List.of(), null, false)), 2);

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.SUCCEEDED, taskId, null)),
                worker.runOnce());
        assertEquals(List.of(), approvals.saved);
    }

    @Test
    void rejectsInvalidEstimates() {
        assertRejectedEstimate(Map.of());
        assertRejectedEstimate(Map.of("estimatedCost", "ten dollars"));
        assertRejectedEstimate(Map.of("estimatedCost", "-1.00"));
        assertRejectedEstimate(Map.of("estimatedCost", "0.10", "currency", "not-a-currency"));
        assertEquals(List.of(), billing.reserved);
    }

    @Test
    void rejectsInvalidConstruction() {
        AgentGateway agent = agentNeverCalled();
        MediaTaskService media = mediaService(3);
        assertThrows(BizException.class,
                () -> new TaskWorker(null, repository, agent, applier, publisher, billing, assets, approvals,
                        media, FixedBackoff.of(Duration.ofSeconds(30)), scheduler, 3));
        assertThrows(BizException.class,
                () -> new TaskWorker(queue, repository, agent, applier, publisher, billing, null, approvals,
                        media, FixedBackoff.of(Duration.ofSeconds(30)), scheduler, 3));
        assertThrows(BizException.class,
                () -> new TaskWorker(queue, repository, agent, applier, publisher, billing, assets, null,
                        media, FixedBackoff.of(Duration.ofSeconds(30)), scheduler, 3));
        assertThrows(BizException.class,
                () -> new TaskWorker(queue, repository, agent, applier, publisher, billing, assets, approvals,
                        null, FixedBackoff.of(Duration.ofSeconds(30)), scheduler, 3));
        assertThrows(BizException.class,
                () -> new TaskWorker(queue, repository, agent, applier, publisher, billing, assets, approvals,
                        media, FixedBackoff.of(Duration.ofSeconds(30)), null, 3));
        assertThrows(BizException.class,
                () -> new TaskWorker(queue, repository, agent, applier, publisher, billing, assets, approvals,
                        media, FixedBackoff.of(Duration.ofSeconds(30)), scheduler, 0));
    }

    @Test
    void routesMediaTasksToTheMediaServiceInsteadOfTheAgent() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("receipt-21", taskId);
        queue.deliver(message);
        Task pending = new Task(taskId, Id.generate(), 1, "a red fox", null, null,
                Map.of("kind", "media", "capability", "image", "estimatedCost", "0.10"), TaskStatus.PENDING,
                null, null, 0, CREATED_AT);
        repository.put(pending);
        channels.put(new Channel(Id.generate(), "images", true,
                List.of(new ChannelModel("flux-1", ChannelCapability.IMAGE))));
        channelGateway.response = new ChannelResponse("https://cdn/a.png",
                List.of(new GenerationArtifact("https://cdn/a.png", "image/png", Map.of())), List.of(), null,
                ChannelUsage.empty(), Map.of());
        TaskWorker worker = worker(agentNeverCalled(), 3);

        Optional<TaskWorkerOutcome> outcome = worker.runOnce();

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.SUCCEEDED, taskId, null)), outcome);
        assertEquals(List.of("images:flux-1"), channelGateway.invokedKeys);
        assertEquals(List.of(Money.of("0.10", "CNY")), billing.reserved);
        assertEquals(List.of(TaskRequestHash.of(pending)), billing.requestHashes);
        assertEquals(List.of(Money.of("0.10", "CNY")), billing.settled);
        assertEquals(List.of(), applier.batches);
        assertEquals(TaskStatus.SUCCEEDED, repository.get(taskId).status());
        assertEquals(1, repository.get(taskId).attemptCount());
        assertEquals(List.of(TaskStatus.RUNNING, TaskStatus.SUCCEEDED), publisher.statuses);
        assertEquals(List.of(message), queue.acknowledged);
        assertEquals("https://cdn/a.png", singleAsset().uri());
        assertEquals("image/png", singleAsset().mediaType());
    }

    @Test
    void doesNotRunTheAgentAgainWhileAnApprovalIsPending() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("receipt-22", taskId);
        queue.deliver(message);
        Task running = task(taskId, TaskStatus.RUNNING, checkpoint(), 1, Map.of("estimatedCost", "0.10"));
        repository.put(running);
        approvals.save(pendingApproval(taskId));
        TaskWorker worker = worker(agentNeverCalled(), 3);

        Optional<TaskWorkerOutcome> outcome = worker.runOnce();

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.APPROVAL_PENDING, taskId, null)),
                outcome);
        assertEquals(running, repository.get(taskId));
        assertEquals(1, approvals.saved.size());
        assertEquals(List.of(message), queue.acknowledged);
        assertEquals(List.of(), billing.reserved);
        assertEquals(List.of(), publisher.statuses);
        assertEquals(List.of(), applier.batches);
    }

    @Test
    void restoresARecoveredParkedTaskToRunningWithoutRerunningTheAgent() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("receipt-23", taskId);
        queue.deliver(message);
        repository.put(task(taskId, TaskStatus.RETRYING, checkpoint(), 1, Map.of("estimatedCost", "0.10")));
        approvals.save(pendingApproval(taskId));
        TaskWorker worker = worker(agentNeverCalled(), 3);

        Optional<TaskWorkerOutcome> outcome = worker.runOnce();

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.APPROVAL_PENDING, taskId, null)),
                outcome);
        assertEquals(TaskStatus.RUNNING, repository.get(taskId).status());
        assertEquals(List.of(TaskStatus.RUNNING), publisher.statuses);
        assertEquals(List.of(message), queue.acknowledged);
        assertEquals(List.of(), billing.reserved);
    }

    @Test
    void failsARetriedTaskWhoseAttemptBudgetIsExhausted() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("receipt-24", taskId);
        queue.deliver(message);
        repository.put(task(taskId, TaskStatus.RETRYING, checkpoint(), 3, Map.of("estimatedCost", "0.10")));
        TaskWorker worker = worker(agentNeverCalled(), 3);

        Optional<TaskWorkerOutcome> outcome = worker.runOnce();

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.FAILED, taskId, null)), outcome);
        Task saved = repository.get(taskId);
        assertEquals(TaskStatus.FAILED, saved.status());
        assertEquals(new TaskFailure("ATTEMPTS_EXHAUSTED", "Retry attempts exhausted"), saved.failure());
        assertEquals(checkpoint(), saved.checkpoint());
        assertEquals(List.of(taskId), billing.released);
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of("ATTEMPTS_EXHAUSTED:Retry attempts exhausted"), publisher.errors);
        assertEquals(List.of(TaskStatus.FAILED), publisher.statuses);
        assertEquals(List.of(), scheduler.describeScheduled());
        assertEquals(List.of(message), queue.acknowledged);
    }

    @Test
    void failsTheTaskWhenTheCostReservationIsRejected() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("receipt-25", taskId);
        queue.deliver(message);
        repository.put(task(taskId, TaskStatus.PENDING, null, 0, Map.of("estimatedCost", "0.10")));
        billing.reserveFailure = new BizException(CommunalErrorCode.CONFLICT, "wallet");
        TaskWorker worker = worker(agentNeverCalled(), 3);

        Optional<TaskWorkerOutcome> outcome = worker.runOnce();

        assertEquals(Optional.of(new TaskWorkerOutcome(TaskWorkerOutcome.State.FAILED, taskId, null)), outcome);
        Task saved = repository.get(taskId);
        assertEquals(TaskStatus.FAILED, saved.status());
        assertEquals("COMMUNAL_1009", saved.failure().code());
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(TaskStatus.FAILED), publisher.statuses);
        assertEquals(1, publisher.errors.size());
        assertEquals(List.of(message), queue.acknowledged);
    }

    private static OperationApproval pendingApproval(Id taskId) {
        List<Operation> operations = List.of(operation(taskId));
        return new OperationApproval(Id.generate(), taskId, ApprovalOperationsHash.of(operations), operations,
                ApprovalStatus.PENDING, CREATED_AT, null, null);
    }

    private void assertRejectedEstimate(Map<String, Object> options) {
        Id taskId = Id.generate();
        queue.deliver(new TaskMessage("receipt-" + taskId.value(), taskId));
        repository.put(task(taskId, TaskStatus.PENDING, null, 0, options));
        TaskWorker worker = worker(agentNeverCalled(), 3);

        assertEquals(TaskErrorCode.INVALID_ESTIMATE,
                assertThrows(BizException.class, worker::runOnce).errorCode());
        assertEquals(TaskStatus.PENDING, repository.get(taskId).status());
    }

    private MediaAsset singleAsset() {
        assertEquals(1, assets.saved.size());
        return assets.saved.get(0);
    }

    private TaskWorker worker(AgentGateway agent, int maxAttempts) {
        TaskWorker created = new TaskWorker(queue, repository, agent, applier, publisher, billing, assets, approvals,
                mediaService(maxAttempts), FixedBackoff.of(Duration.ofSeconds(30)), scheduler, maxAttempts);
        created.useTransactions(transactionManager);
        return created;
    }

    private MediaTaskService mediaService(int maxAttempts) {
        return new MediaTaskService(repository, channels, channelGateway, invocations, passThroughKernel(), assets,
                billing, publisher, new ModelAdmissionLimiter(2, Clock.fixed(CREATED_AT, ZoneOffset.UTC)),
                Clock.fixed(CREATED_AT, ZoneOffset.UTC), FixedBackoff.of(Duration.ofSeconds(30)), scheduler,
                providerPollingService(), Duration.ofSeconds(5), maxAttempts);
    }

    private ProviderPollingService providerPollingService() {
        return new ProviderPollingService(repository, channels, new TaskWorkerTest.AsyncGatewayStub(), invocations,
                assets, billing, publisher, passThroughKernel(), Clock.fixed(CREATED_AT, ZoneOffset.UTC));
    }

    private static final class AsyncGatewayStub implements AsyncChannelGateway {

        @Override
        public String submit(Channel channel, ChannelRequest request) {
            throw new AssertionError("submit must not be called");
        }

        @Override
        public ChannelTaskState poll(Channel channel, String providerTaskId) {
            throw new AssertionError("poll must not be called");
        }

        @Override
        public void cancel(Channel channel, String providerTaskId) {
            throw new AssertionError("cancel must not be called");
        }
    }

    private static MemoryKernelGateway passThroughKernel() {
        return new MemoryKernelGateway() {
            @Override
            public String recall(String sessionId, String prompt) {
                return prompt;
            }

            @Override
            public void remember(String sessionId, String userText, String assistantText) {
            }
        };
    }

    private static AgentGateway agentNeverCalled() {
        return agent((running, resume) -> {
            throw new AssertionError("agent gateway must not be called");
        });
    }

    @Test
    void forwardsStreamingDeltasToPublisher() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("receipt-1", taskId);
        queue.deliver(message);
        repository.put(task(taskId, TaskStatus.PENDING, null, 0, Map.of("estimatedCost", "0.10")));
        TaskWorker worker = worker(streamingAgent((task, resumeFrom, listener) -> {
            listener.onDelta(AgentDeltaChannel.PLAN, "plan");
            listener.onDelta(AgentDeltaChannel.TEXT, "hello");
            return AgentRunResult.succeeded(List.of(), checkpoint(), false);
        }), 3);

        worker.runOnce();

        assertEquals(List.of("plan:plan", "text:hello"), publisher.deltas);
    }

    private static AgentGateway agent(AgentRun run) {
        return new AgentGateway() {
            @Override
            public AgentRunResult run(Task task, TaskCheckpoint resumeFrom) {
                return run.run(task, resumeFrom);
            }

            @Override
            public void cancel(Id taskId) {
                throw new AssertionError("cancel must not be called");
            }
        };
    }

    private static AgentGateway streamingAgent(StreamingRun run) {
        return new AgentGateway() {
            @Override
            public AgentRunResult run(Task task, TaskCheckpoint resumeFrom) {
                throw new AssertionError("run must not be called");
            }

            @Override
            public AgentRunResult runStreaming(Task task, TaskCheckpoint resumeFrom, AgentDeltaListener listener) {
                return run.run(task, resumeFrom, listener);
            }

            @Override
            public void cancel(Id taskId) {
                throw new AssertionError("cancel must not be called");
            }
        };
    }

    @FunctionalInterface
    private interface AgentRun {
        AgentRunResult run(Task task, TaskCheckpoint resumeFrom);
    }

    @FunctionalInterface
    private interface StreamingRun {
        AgentRunResult run(Task task, TaskCheckpoint resumeFrom, AgentDeltaListener listener);
    }

    private static Task task(Id taskId, TaskStatus status, TaskCheckpoint checkpoint, int attemptCount,
                             Map<String, Object> options) {
        return new Task(taskId, Id.generate(), 1, "draw a cat", "openai", "gpt-image-1", options, status, null,
                checkpoint, attemptCount, CREATED_AT);
    }

    private static TaskCheckpoint checkpoint() {
        return new TaskCheckpoint(List.of("provider-1"),
                List.of(new CheckpointArtifact("file:///a.png", SHA, 10L)), "resume-1", CREATED_AT);
    }

    private static Operation operation(Id taskId) {
        return new Operation(Id.generate(), taskId, "element.add", new OperationTarget(Id.generate(), null),
                Map.of(), null, MutationId.of("task-1-op-1"), 1);
    }

    private static final class RecordingQueue implements TaskQueue {

        private final Deque<TaskMessage> delivered = new ArrayDeque<>();
        private final List<Id> enqueued = new ArrayList<>();
        private final List<TaskMessage> acknowledged = new ArrayList<>();

        void deliver(TaskMessage message) {
            delivered.add(message);
        }

        @Override
        public void enqueue(Id taskId) {
            enqueued.add(taskId);
        }

        @Override
        public Optional<TaskMessage> poll() {
            return Optional.ofNullable(delivered.poll());
        }

        @Override
        public void acknowledge(TaskMessage message) {
            acknowledged.add(message);
        }
    }

    private static final class RecordingScheduler implements DelayedTaskScheduler {

        private final List<Map.Entry<Id, Duration>> scheduled = new ArrayList<>();

        List<String> describeScheduled() {
            return scheduled.stream().map(entry -> entry.getKey() + "@" + entry.getValue()).toList();
        }

        @Override
        public void schedule(Id taskId, Duration delay) {
            scheduled.add(Map.entry(taskId, delay));
        }

        @Override
        public List<Id> pollDue(int limit) {
            return List.of();
        }

        @Override
        public void clear(Id taskId) {
        }
    }

    private static final class InMemoryTaskRepository implements TaskRepository {

        private final Map<Id, Task> tasks = new HashMap<>();
        private boolean failNextSucceededSave;

        void put(Task task) {
            tasks.put(task.taskId(), task);
        }

        Task get(Id taskId) {
            return tasks.get(taskId);
        }

        void failNextSucceededSave() {
            failNextSucceededSave = true;
        }

        @Override
        public Optional<Task> findById(Id taskId) {
            return Optional.ofNullable(tasks.get(taskId));
        }

        @Override
        public List<Task> findActiveByCanvas(Id canvasId) {
            return tasks.values().stream()
                    .filter(task -> task.canvasId().equals(canvasId) && !isTerminal(task.status()))
                    .toList();
        }

        @Override
        public PageResponse<Task> search(TaskSearchCriteria criteria, PageRequest page) {
            List<Task> matches = tasks.values().stream()
                    .filter(task -> task.canvasId().equals(criteria.canvasId()))
                    .filter(task -> criteria.statuses().isEmpty() || criteria.statuses().contains(task.status()))
                    .toList();
            return PageResponse.of(matches, matches.size(), page);
        }

        @Override
        public TaskStatusSummary summarize(Id canvasId) {
            throw new AssertionError("summarize must not be called");
        }

        @Override
        public void save(Task task) {
            if (failNextSucceededSave && task.status() == TaskStatus.SUCCEEDED) {
                failNextSucceededSave = false;
                throw new BizException(CommunalErrorCode.SERVICE_UNAVAILABLE, task.taskId().value());
            }
            tasks.put(task.taskId(), task);
        }

        private static boolean isTerminal(TaskStatus status) {
            return status == TaskStatus.SUCCEEDED || status == TaskStatus.FAILED || status == TaskStatus.CANCELLED;
        }
    }

    private static final class RecordingApplier implements CanvasOperationApplier {

        private final List<List<Operation>> batches = new ArrayList<>();
        private final List<Boolean> replayed = new ArrayList<>();
        private final Set<MutationId> applied = new java.util.HashSet<>();
        private Runnable duringApply = () -> {
        };

        @Override
        public ApplyResult apply(List<Operation> operations) {
            duringApply.run();
            batches.add(operations);
            boolean known = operations.stream().allMatch(operation -> applied.contains(operation.idempotencyKey()));
            replayed.add(known);
            operations.forEach(operation -> applied.add(operation.idempotencyKey()));
            return new ApplyResult(known, List.of());
        }
    }

    private static final class RecordingPublisher implements TaskProgressPublisher {

        private final List<TaskStatus> statuses = new ArrayList<>();
        private final List<String> progresses = new ArrayList<>();
        private final List<List<Operation>> results = new ArrayList<>();
        private final List<String> errors = new ArrayList<>();
        private final List<String> deltas = new ArrayList<>();

        @Override
        public void status(Id taskId, TaskStatus status) {
            statuses.add(status);
        }

        @Override
        public void progress(Id taskId, double percent, String message) {
            progresses.add(percent + ":" + message);
        }

        @Override
        public void delta(Id taskId, AgentDeltaChannel channel, String delta) {
            deltas.add(channel.wireValue() + ":" + delta);
        }

        @Override
        public void result(Id taskId, List<Operation> operations) {
            results.add(operations);
        }

        @Override
        public void error(Id taskId, String code, String message) {
            errors.add(code + ":" + message);
        }
    }

    private static final class RecordingBilling implements BillingGateway {

        private final List<Money> reserved = new ArrayList<>();
        private final List<String> requestHashes = new ArrayList<>();
        private final List<Money> settled = new ArrayList<>();
        private final List<Id> released = new ArrayList<>();
        private BizException reserveFailure;

        @Override
        public Money balance() {
            return Money.zero("CNY");
        }

        @Override
        public void reserve(Id taskId, Money estimatedCost, String requestHash) {
            if (reserveFailure != null) {
                throw reserveFailure;
            }
            reserved.add(estimatedCost);
            requestHashes.add(requestHash);
        }

        @Override
        public void settle(Id taskId, Money actualCost) {
            settled.add(actualCost);
        }

        @Override
        public void release(Id taskId) {
            released.add(taskId);
        }

        @Override
        public void forfeit(Id taskId) {
            throw new AssertionError("forfeit must not be called");
        }

        @Override
        public void credit(String reference, Money amount) {
            throw new AssertionError("credit must not be called");
        }
    }

    private static final class RecordingAssetRepository implements AssetRepository {

        private final Map<Id, MediaAsset> assets = new HashMap<>();
        private final List<MediaAsset> saved = new ArrayList<>();

        void put(MediaAsset asset) {
            assets.put(asset.assetId(), asset);
        }

        @Override
        public void save(MediaAsset asset) {
            saved.add(asset);
            assets.put(asset.assetId(), asset);
        }

        @Override
        public Optional<MediaAsset> findById(Id assetId) {
            return Optional.ofNullable(assets.get(assetId));
        }

        @Override
        public List<MediaAsset> findByTask(Id taskId) {
            return assets.values().stream()
                    .filter(asset -> taskId.equals(asset.taskId()))
                    .toList();
        }

        @Override
        public List<MediaAsset> findByCanvas(Id canvasId) {
            return assets.values().stream()
                    .filter(asset -> canvasId.equals(asset.canvasId()))
                    .toList();
        }

        @Override
        public void softDelete(Id assetId, Instant at) {
            throw new AssertionError("softDelete must not be called");
        }

        @Override
        public List<MediaAsset> findDeletedBefore(Instant cutoff, int limit) {
            throw new AssertionError("findDeletedBefore must not be called");
        }

        @Override
        public void purge(Id assetId) {
            throw new AssertionError("purge must not be called");
        }
    }

    private static final class RecordingChannelRepository implements ChannelRepository {

        private final Map<ChannelCapability, List<Channel>> channels = new HashMap<>();

        void put(Channel channel) {
            channels.put(channel.models().get(0).capability(), List.of(channel));
        }

        @Override
        public Optional<Channel> findById(Id channelId) {
            throw new AssertionError("findById must not be called");
        }

        @Override
        public List<Channel> findByCapability(ChannelCapability capability) {
            return channels.getOrDefault(capability, List.of());
        }

        @Override
        public void save(Channel channel) {
            throw new AssertionError("save must not be called");
        }
    }

    private static final class RecordingChannelGateway implements ChannelGateway {

        private final List<String> invokedKeys = new ArrayList<>();
        private ChannelResponse response;

        @Override
        public boolean supports(ChannelCapability capability) {
            return true;
        }

        @Override
        public ChannelResponse invoke(ChannelCapability capability, Channel channel, ChannelRequest request) {
            invokedKeys.add(channel.name() + ':' + request.modelId());
            return response;
        }
    }

    private static final class RecordingApprovalRepository implements ApprovalRepository {

        private final List<OperationApproval> saved = new ArrayList<>();

        @Override
        public void save(OperationApproval approval) {
            saved.add(approval);
        }

        @Override
        public Optional<OperationApproval> findById(Id approvalId) {
            return saved.stream()
                    .filter(approval -> approval.approvalId().equals(approvalId))
                    .findFirst();
        }

        @Override
        public Optional<OperationApproval> findPendingByTask(Id taskId) {
            return saved.stream()
                    .filter(approval -> approval.taskId().equals(taskId)
                            && approval.status() == ApprovalStatus.PENDING)
                    .findFirst();
        }

        @Override
        public PageResponse<OperationApproval> search(ApprovalSearchCriteria criteria, PageRequest page) {
            throw new AssertionError("search must not be called");
        }

        @Override
        public int cancelPendingByTask(Id taskId) {
            throw new AssertionError("cancelPendingByTask must not be called");
        }

        @Override
        public boolean decide(Id approvalId, ApprovalStatus status, String decidedBy) {
            throw new AssertionError("decide must not be called");
        }
    }
}
