package cn.tolim.righthand.task.media;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.channel.AsyncChannelGateway;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelCost;
import cn.tolim.righthand.domain.channel.ChannelInvocation;
import cn.tolim.righthand.domain.channel.ChannelModel;
import cn.tolim.righthand.domain.channel.ChannelRepository;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelResponse;
import cn.tolim.righthand.domain.channel.ChannelTaskState;
import cn.tolim.righthand.domain.channel.ChannelUsage;
import cn.tolim.righthand.domain.channel.GenerationArtifact;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.memory.MemoryKernelGateway;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentDeltaChannel;
import cn.tolim.righthand.domain.task.CheckpointArtifact;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskCheckpoint;
import cn.tolim.righthand.domain.task.TaskFailure;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.domain.task.TaskSearchCriteria;
import cn.tolim.righthand.domain.task.TaskStatusSummary;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.tolim.righthand.task.error.TaskErrorCode;

class ProviderPollingServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final String SHA = "a".repeat(64);
    private static final String PROVIDER_TASK_ID = "provider-1";

    private final InMemoryTaskRepository tasks = new InMemoryTaskRepository();
    private final InMemoryChannelRepository channels = new InMemoryChannelRepository();
    private final StubAsyncGateway gateway = new StubAsyncGateway();
    private final RecordingAssetRepository assets = new RecordingAssetRepository();
    private final RecordingBilling billing = new RecordingBilling();
    private final RecordingPublisher publisher = new RecordingPublisher();
    private final RecordingMemoryKernel memoryKernel = new RecordingMemoryKernel();
    private final RecordingChannelInvocationRepository invocations = new RecordingChannelInvocationRepository();
    private final ProviderPollingService service = new ProviderPollingService(tasks, channels, gateway, invocations,
            assets, billing, publisher, memoryKernel, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void publishesProgressWhileTheProviderRuns() {
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"));
        tasks.put(task);
        gateway.state = ChannelTaskState.running();

        Task polled = service.poll(task);

        assertSame(task, polled);
        assertEquals(List.of("openai:" + PROVIDER_TASK_ID), gateway.polls);
        assertEquals(List.of("50.0:provider task running"), publisher.progresses);
        assertEquals(List.of(), tasks.saved);
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(), assets.saved);
    }

    @Test
    void leavesPendingProviderTasksUntouched() {
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"));
        gateway.state = ChannelTaskState.pending();

        Task polled = service.poll(task);

        assertSame(task, polled);
        assertEquals(List.of("openai:" + PROVIDER_TASK_ID), gateway.polls);
        assertEquals(List.of(), publisher.progresses);
        assertEquals(List.of(), publisher.statuses);
        assertEquals(List.of(), tasks.saved);
    }

    @Test
    void registersArtifactsAndSettlesTheActualCostWhenTheProviderSucceeds() {
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"));
        tasks.put(task);
        gateway.state = ChannelTaskState.succeeded(response(Map.of("sha256", SHA, "sizeBytes", 10),
                new ChannelCost(Money.of("0.20", "CNY"), Money.of("0.12", "CNY"))));

        Task polled = service.poll(task);

        assertEquals(TaskStatus.SUCCEEDED, polled.status());
        Task saved = tasks.get(task.taskId());
        assertEquals(TaskStatus.SUCCEEDED, saved.status());
        assertEquals(List.of(PROVIDER_TASK_ID), saved.checkpoint().providerTaskIds());
        assertEquals("resume-1", saved.checkpoint().resumeToken());
        assertEquals(NOW, saved.checkpoint().updatedAt());
        assertEquals(List.of(new CheckpointArtifact("file:///a.png", SHA, 10L)), saved.checkpoint().artifacts());
        assertEquals(List.of(Money.of("0.12", "CNY")), billing.settled);
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(List.of()), publisher.results);
        assertEquals(List.of(TaskStatus.SUCCEEDED), publisher.statuses);
        assertEquals(List.of(task.taskId().value() + ":image/png file:///a.png"), memoryKernel.remembered);
        MediaAsset asset = singleAsset();
        assertEquals(task.taskId(), asset.taskId());
        assertEquals(task.canvasId(), asset.canvasId());
        assertEquals("file:///a.png", asset.uri());
        assertEquals("image/png", asset.mediaType());
        assertEquals(10L, asset.sizeBytes());
        assertEquals(SHA, asset.sha256());
        assertEquals(NOW, asset.createdAt());
    }

    @Test
    void settlesTheEstimateWhenTheProviderReportsNoCost() {
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"));
        tasks.put(task);
        gateway.state = ChannelTaskState.succeeded(response(Map.of(), null));

        service.poll(task);

        assertEquals(List.of(Money.of("0.10", "CNY")), billing.settled);
        assertEquals(0L, singleAsset().sizeBytes());
        assertNull(singleAsset().sha256());
        assertEquals(List.of(), tasks.get(task.taskId()).checkpoint().artifacts());
    }

    @Test
    void skipsArtifactsThatAreAlreadyRegisteredForTheTask() {
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"));
        tasks.put(task);
        assets.put(new MediaAsset(Id.generate(), task.taskId(), task.canvasId(), "file:///a.png", "image/png", 10L,
                null, null, null, SHA, NOW));
        gateway.state = ChannelTaskState.succeeded(response(Map.of("sha256", SHA, "sizeBytes", 10), null));

        service.poll(task);

        assertEquals(List.of(), assets.saved);
        assertEquals(List.of(new CheckpointArtifact("file:///a.png", SHA, 10L)),
                tasks.get(task.taskId()).checkpoint().artifacts());
    }

    @Test
    void marksTheTaskRetryingWhileAttemptsRemain() {
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"));
        tasks.put(task);
        gateway.state = ChannelTaskState.failed("PROVIDER_TIMEOUT", "provider timed out");

        Task polled = service.poll(task);

        assertEquals(TaskStatus.RETRYING, polled.status());
        assertEquals(TaskStatus.RETRYING, tasks.get(task.taskId()).status());
        assertEquals(List.of(), tasks.get(task.taskId()).checkpoint().providerTaskIds());
        assertEquals(List.of(TaskStatus.RETRYING), publisher.statuses);
        assertEquals(List.of(), publisher.errors);
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of(), billing.released);
    }

    @Test
    void failsWithAProviderTimeoutWhenTheProviderOutlivesThePollTimeout() {
        ProviderPollingService timedOut = new ProviderPollingService(tasks, channels, gateway, invocations, assets,
                billing, publisher, memoryKernel, Clock.fixed(NOW.plusSeconds(61), ZoneOffset.UTC), 1,
                Duration.ofMinutes(1));
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"));
        tasks.put(task);

        Task polled = timedOut.poll(task);

        assertEquals(TaskStatus.FAILED, polled.status());
        assertEquals("PROVIDER_TIMEOUT", tasks.get(task.taskId()).failure().code());
        assertEquals(List.of(task.taskId()), billing.released);
        assertEquals(List.of("PROVIDER_TIMEOUT:Provider task did not finish before the timeout"), publisher.errors);
        assertEquals(List.of(TaskStatus.FAILED), publisher.statuses);
        assertEquals(List.of(), gateway.polls);
        ChannelInvocation recorded = invocations.recorded().get(0);
        assertEquals("openai", recorded.channelName());
        assertEquals("gpt-image-1", recorded.modelId());
        assertFalse(recorded.success());
        assertEquals("PROVIDER_TIMEOUT", recorded.errorCode());
        assertEquals(61_000L, recorded.latencyMs());
    }

    @Test
    void leavesTheTaskRunningWhenThePollStaysInsideTheTimeout() {
        ProviderPollingService patient = new ProviderPollingService(tasks, channels, gateway, invocations, assets,
                billing, publisher, memoryKernel, Clock.fixed(NOW.plusSeconds(59), ZoneOffset.UTC), 1,
                Duration.ofMinutes(1));
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"));
        tasks.put(task);
        gateway.state = ChannelTaskState.running();

        Task polled = patient.poll(task);

        assertEquals(TaskStatus.RUNNING, polled.status());
        assertEquals(List.of("openai:" + PROVIDER_TASK_ID), gateway.polls);
    }

    @Test
    void recordsTheProviderSuccessWithTheLatencyFromSubmissionToResult() {
        ProviderPollingService advanced = new ProviderPollingService(tasks, channels, gateway, invocations, assets,
                billing, publisher, memoryKernel, Clock.fixed(NOW.plusSeconds(120), ZoneOffset.UTC), 1,
                Duration.ofMinutes(30));
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"));
        tasks.put(task);
        gateway.state = ChannelTaskState.succeeded(response(Map.of("sha256", SHA, "sizeBytes", 10), null));

        advanced.poll(task);

        ChannelInvocation recorded = invocations.recorded().get(0);
        assertEquals("openai", recorded.channelName());
        assertEquals("gpt-image-1", recorded.modelId());
        assertEquals(ChannelCapability.IMAGE, recorded.capability());
        assertEquals(task.taskId(), recorded.taskId());
        assertTrue(recorded.success());
        assertEquals(120_000L, recorded.latencyMs());
        assertNull(recorded.errorCode());
        assertEquals(NOW.plusSeconds(120), recorded.createdAt());
    }

    @Test
    void recordsTheProviderFailureWithItsCode() {
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"));
        tasks.put(task);
        gateway.state = ChannelTaskState.failed("PROVIDER_REJECTED", "provider rejected the request");

        service.poll(task);

        assertEquals(1, invocations.recorded().size());
        ChannelInvocation recorded = invocations.recorded().get(0);
        assertFalse(recorded.success());
        assertEquals("PROVIDER_REJECTED", recorded.errorCode());
        assertEquals(0L, recorded.latencyMs());
    }

    @Test
    void doesNotRecordWhileTheProviderStillRuns() {
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"));
        gateway.state = ChannelTaskState.pending();
        service.poll(task);
        gateway.state = ChannelTaskState.running();
        service.poll(task);

        assertEquals(List.of(), invocations.recorded());
    }

    @Test
    void doesNotRecordAProviderCancellation() {
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"));
        tasks.put(task);
        gateway.state = ChannelTaskState.cancelled();

        service.poll(task);

        assertEquals(List.of(), invocations.recorded());
    }

    @Test
    void keepsThePollOutcomeWhenTheInvocationRecordFails() {
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"));
        tasks.put(task);
        gateway.state = ChannelTaskState.succeeded(response(Map.of(), null));
        invocations.failWith(new IllegalStateException("invocation store down"));

        Task polled = service.poll(task);

        assertEquals(TaskStatus.SUCCEEDED, polled.status());
        assertEquals(TaskStatus.SUCCEEDED, tasks.get(task.taskId()).status());
    }

    @Test
    void recordsAFailedProviderSubmission() {
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"), null);
        gateway.submitFailure = new IllegalStateException("provider down");

        assertThrows(IllegalStateException.class,
                () -> service.submit(task, channel(), ChannelRequest.of("gpt-image-1", "draw a cat")));

        assertEquals(1, invocations.recorded().size());
        ChannelInvocation recorded = invocations.recorded().get(0);
        assertEquals("openai", recorded.channelName());
        assertEquals("gpt-image-1", recorded.modelId());
        assertEquals(ChannelCapability.IMAGE, recorded.capability());
        assertFalse(recorded.success());
        assertEquals("PROVIDER_ERROR", recorded.errorCode());
    }

    @Test
    void submitsTheProviderTaskAndParksItsIdentifier() {
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"), null);
        gateway.submitted = "provider-2";

        Task parked = service.submit(task, channel(), ChannelRequest.of("gpt-image-1", "draw a cat"));

        assertEquals(List.of("provider-2"), parked.checkpoint().providerTaskIds());
        assertEquals("openai", parked.checkpoint().resumeToken());
        assertEquals(NOW, parked.checkpoint().updatedAt());
        assertEquals(TaskStatus.RUNNING, parked.status());
        assertEquals(List.of("openai:draw a cat"), gateway.submits);
        assertEquals(List.of(), invocations.recorded());
    }

    @Test
    void failsTerminallyAndReleasesTheReservationWhenAttemptsAreExhausted() {
        ProviderPollingService exhausted = new ProviderPollingService(tasks, channels, gateway, invocations, assets,
                billing, publisher, memoryKernel, Clock.fixed(NOW, ZoneOffset.UTC), 1);
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"));
        tasks.put(task);
        gateway.state = ChannelTaskState.failed("PROVIDER_TIMEOUT", "provider timed out");

        Task polled = exhausted.poll(task);

        assertEquals(TaskStatus.FAILED, polled.status());
        assertEquals(new TaskFailure("PROVIDER_TIMEOUT", "provider timed out"), tasks.get(task.taskId()).failure());
        assertEquals(List.of(task.taskId()), billing.released);
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of("PROVIDER_TIMEOUT:provider timed out"), publisher.errors);
        assertEquals(List.of(TaskStatus.FAILED), publisher.statuses);
    }

    @Test
    void cancelsAndReleasesTheReservationWhenTheProviderCancelled() {
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"));
        tasks.put(task);
        gateway.state = ChannelTaskState.cancelled();

        Task polled = service.poll(task);

        assertEquals(TaskStatus.CANCELLED, polled.status());
        assertEquals(TaskStatus.CANCELLED, tasks.get(task.taskId()).status());
        assertNull(tasks.get(task.taskId()).failure());
        assertEquals(List.of(task.taskId()), billing.released);
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of(), publisher.errors);
        assertEquals(List.of(TaskStatus.CANCELLED), publisher.statuses);
    }

    @Test
    void ignoresTasksThatAreNotMediaAsync() {
        Task task = runningTask(Map.of("estimatedCost", "0.10"));

        Task polled = service.poll(task);

        assertSame(task, polled);
        assertEquals(List.of(), gateway.polls);
        assertEquals(List.of(), publisher.progresses);
    }

    @Test
    void ignoresTasksThatAreNotRunning() {
        Task task = task(TaskStatus.RETRYING, 1, Map.of("kind", "media-async", "estimatedCost", "0.10"),
                checkpoint(PROVIDER_TASK_ID));

        Task polled = service.poll(task);

        assertSame(task, polled);
        assertEquals(List.of(), gateway.polls);
    }

    @Test
    void ignoresTasksWithoutAProviderTaskId() {
        Task pending = task(TaskStatus.RUNNING, 1, Map.of("kind", "media-async", "estimatedCost", "0.10"), null);
        Task empty = task(TaskStatus.RUNNING, 1, Map.of("kind", "media-async", "estimatedCost", "0.10"),
                checkpoint());

        assertSame(pending, service.poll(pending));
        assertSame(empty, service.poll(empty));
        assertEquals(List.of(), gateway.polls);
    }

    @Test
    void findsTheChannelByModelWhenTheProviderNameIsAbsent() {
        Task task = new Task(Id.generate(), Id.generate(), 1, "draw a cat", null, "gpt-image-1",
                Map.of("kind", "media-async", "estimatedCost", "0.10"), TaskStatus.RUNNING, null,
                checkpoint(PROVIDER_TASK_ID), 1, NOW);
        gateway.state = ChannelTaskState.running();

        service.poll(task);

        assertEquals(List.of("openai:" + PROVIDER_TASK_ID), gateway.polls);
    }

    @Test
    void rejectsAnUnknownChannel() {
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"));
        channels.clear();

        assertEquals(TaskErrorCode.CHANNEL_NOT_FOUND,
                assertThrows(BizException.class, () -> service.poll(task)).errorCode());
        assertEquals(List.of(), gateway.polls);
    }

    @Test
    void cancelRemoteSendsTheProviderTaskId() {
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"));

        service.cancelRemote(task);

        assertEquals(List.of(PROVIDER_TASK_ID), gateway.cancels);
    }

    @Test
    void cancelRemoteIgnoresAProviderFailure() {
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"));
        gateway.cancelFailure = new BizException(CommunalErrorCode.SERVICE_UNAVAILABLE, "provider");

        service.cancelRemote(task);

        assertFalse(gateway.cancels.contains(PROVIDER_TASK_ID));
    }

    @Test
    void cancelRemoteSkipsTasksWithoutAProviderTaskId() {
        Task task = runningTask(Map.of("kind", "media-async", "estimatedCost", "0.10"), checkpoint());

        service.cancelRemote(task);

        assertEquals(List.of(), gateway.cancels);
    }

    @Test
    void rejectsInvalidConstruction() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        assertThrows(BizException.class,
                () -> new ProviderPollingService(null, channels, gateway, invocations, assets, billing, publisher,
                        memoryKernel, clock));
        assertThrows(BizException.class,
                () -> new ProviderPollingService(tasks, null, gateway, invocations, assets, billing, publisher,
                        memoryKernel, clock));
        assertThrows(BizException.class,
                () -> new ProviderPollingService(tasks, channels, null, invocations, assets, billing, publisher,
                        memoryKernel, clock));
        assertThrows(BizException.class,
                () -> new ProviderPollingService(tasks, channels, gateway, null, assets, billing, publisher,
                        memoryKernel, clock));
        assertThrows(BizException.class,
                () -> new ProviderPollingService(tasks, channels, gateway, invocations, null, billing, publisher,
                        memoryKernel, clock));
        assertThrows(BizException.class,
                () -> new ProviderPollingService(tasks, channels, gateway, invocations, assets, null, publisher,
                        memoryKernel, clock));
        assertThrows(BizException.class,
                () -> new ProviderPollingService(tasks, channels, gateway, invocations, assets, billing, null,
                        memoryKernel, clock));
        assertThrows(BizException.class,
                () -> new ProviderPollingService(tasks, channels, gateway, invocations, assets, billing, publisher,
                        null, clock));
        assertThrows(BizException.class,
                () -> new ProviderPollingService(tasks, channels, gateway, invocations, assets, billing, publisher,
                        memoryKernel, null));
        assertThrows(BizException.class,
                () -> new ProviderPollingService(tasks, channels, gateway, invocations, assets, billing, publisher,
                        memoryKernel, clock, 0));
        assertThrows(BizException.class,
                () -> new ProviderPollingService(tasks, channels, gateway, invocations, assets, billing, publisher,
                        memoryKernel, clock, 1, Duration.ZERO));
    }

    private MediaAsset singleAsset() {
        assertEquals(1, assets.saved.size());
        return assets.saved.get(0);
    }

    private static Task runningTask(Map<String, Object> options) {
        return task(TaskStatus.RUNNING, 1, options, checkpoint(PROVIDER_TASK_ID));
    }

    private static Task runningTask(Map<String, Object> options, TaskCheckpoint checkpoint) {
        return task(TaskStatus.RUNNING, 1, options, checkpoint);
    }

    private static Task task(TaskStatus status, int attemptCount, Map<String, Object> options,
                             TaskCheckpoint checkpoint) {
        return new Task(Id.generate(), Id.generate(), 1, "draw a cat", "openai", "gpt-image-1", options, status,
                null, checkpoint, attemptCount, NOW);
    }

    private static TaskCheckpoint checkpoint(String... providerTaskIds) {
        return new TaskCheckpoint(List.of(providerTaskIds), List.of(), "resume-1", NOW);
    }

    private static ChannelResponse response(Map<String, Object> artifactMetadata, ChannelCost cost) {
        return new ChannelResponse(null,
                List.of(new GenerationArtifact("file:///a.png", "image/png", artifactMetadata)), List.of(), cost,
                ChannelUsage.empty(), Map.of());
    }

    private static Channel channel() {
        return new Channel(Id.generate(), "openai", true,
                List.of(new ChannelModel("gpt-image-1", ChannelCapability.IMAGE)));
    }

    private static final class InMemoryTaskRepository implements TaskRepository {

        private final Map<Id, Task> tasks = new HashMap<>();
        private final List<Task> saved = new ArrayList<>();

        void put(Task task) {
            tasks.put(task.taskId(), task);
        }

        Task get(Id taskId) {
            return tasks.get(taskId);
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
                    .toList();
            return PageResponse.of(matches, matches.size(), page);
        }

        @Override
        public TaskStatusSummary summarize(Id canvasId) {
            throw new AssertionError("summarize must not be called");
        }

        @Override
        public void save(Task task) {
            saved.add(task);
            tasks.put(task.taskId(), task);
        }

        private static boolean isTerminal(TaskStatus status) {
            return status == TaskStatus.SUCCEEDED || status == TaskStatus.FAILED || status == TaskStatus.CANCELLED;
        }
    }

    private static final class InMemoryChannelRepository implements ChannelRepository {

        private final Map<Id, Channel> channels = new HashMap<>();

        InMemoryChannelRepository() {
            Channel channel = new Channel(Id.generate(), "openai", true,
                    List.of(new ChannelModel("gpt-image-1", ChannelCapability.IMAGE)));
            channels.put(channel.id(), channel);
        }

        void clear() {
            channels.clear();
        }

        @Override
        public Optional<Channel> findById(Id channelId) {
            return Optional.ofNullable(channels.get(channelId));
        }

        @Override
        public List<Channel> findByCapability(ChannelCapability capability) {
            return List.copyOf(channels.values());
        }

        @Override
        public void save(Channel channel) {
            channels.put(channel.id(), channel);
        }
    }

    private static final class StubAsyncGateway implements AsyncChannelGateway {

        private final List<String> polls = new ArrayList<>();
        private final List<String> cancels = new ArrayList<>();
        private final List<String> submits = new ArrayList<>();
        private ChannelTaskState state = ChannelTaskState.running();
        private RuntimeException cancelFailure;
        private RuntimeException submitFailure;
        private String submitted = "provider-submitted";

        @Override
        public String submit(Channel channel, ChannelRequest request) {
            submits.add(channel.name() + ":" + request.prompt());
            if (submitFailure != null) {
                throw submitFailure;
            }
            return submitted;
        }

        @Override
        public ChannelTaskState poll(Channel channel, String providerTaskId) {
            polls.add(channel.name() + ":" + providerTaskId);
            return state;
        }

        @Override
        public void cancel(Channel channel, String providerTaskId) {
            if (cancelFailure != null) {
                throw cancelFailure;
            }
            cancels.add(providerTaskId);
        }
    }

    private static final class RecordingMemoryKernel implements MemoryKernelGateway {

        private final List<String> remembered = new ArrayList<>();

        @Override
        public String recall(String sessionId, String prompt) {
            return prompt;
        }

        @Override
        public void remember(String sessionId, String userText, String assistantText) {
            remembered.add(sessionId + ":" + assistantText);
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

    private static final class RecordingPublisher implements TaskProgressPublisher {

        private final List<TaskStatus> statuses = new ArrayList<>();
        private final List<String> progresses = new ArrayList<>();
        private final List<List<Operation>> results = new ArrayList<>();
        private final List<String> errors = new ArrayList<>();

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
            throw new AssertionError("delta must not be called");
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

        private final List<Money> settled = new ArrayList<>();
        private final List<Id> released = new ArrayList<>();

        @Override
        public Money balance() {
            return Money.zero("CNY");
        }

        @Override
        public void reserve(Id taskId, Money estimatedCost, String requestHash) {
            throw new AssertionError("reserve must not be called");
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
}
