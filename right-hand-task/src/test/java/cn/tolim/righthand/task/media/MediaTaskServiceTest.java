package cn.tolim.righthand.task.media;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.retry.FixedBackoff;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelCost;
import cn.tolim.righthand.domain.channel.ChannelGateway;
import cn.tolim.righthand.domain.channel.ChannelModel;
import cn.tolim.righthand.domain.channel.ChannelRepository;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelResponse;
import cn.tolim.righthand.domain.channel.ChannelUsage;
import cn.tolim.righthand.domain.channel.GenerationArtifact;
import cn.tolim.righthand.domain.memory.MemoryKernelGateway;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentDeltaChannel;
import cn.tolim.righthand.domain.task.DelayedTaskScheduler;
import cn.tolim.righthand.domain.task.Task;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.tolim.righthand.task.worker.TaskWorkerOutcome;
import cn.tolim.righthand.task.error.TaskErrorCode;

class MediaTaskServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Id TASK_ID = Id.generate();
    private static final Id CANVAS_ID = Id.generate();
    private static final String URI = "https://cdn.example/a.png";

    private final InMemoryTaskRepository repository = new InMemoryTaskRepository();
    private final RecordingChannelRepository channels = new RecordingChannelRepository();
    private final RecordingChannelGateway gateway = new RecordingChannelGateway();
    private final RecordingMemoryKernel memory = new RecordingMemoryKernel();
    private final RecordingAssetRepository assets = new RecordingAssetRepository();
    private final RecordingBilling billing = new RecordingBilling();
    private final RecordingPublisher publisher = new RecordingPublisher();
    private final RecordingScheduler scheduler = new RecordingScheduler();

    @Test
    void settlesTheReportedActualCostAndRegistersTheArtifacts() {
        repository.put(task(0, Map.of("estimatedCost", "0.10")));
        channels.put(imageChannel("flux-1"));
        gateway.response = artifactResponse(new ChannelCost(Money.of("0.50", "CNY"), Money.of("0.20", "CNY")));

        TaskWorkerOutcome outcome = service(2, new ModelAdmissionLimiter(1, Clock.fixed(NOW, ZoneOffset.UTC)))
                .executeMedia(repository.task());

        assertEquals(new TaskWorkerOutcome(TaskWorkerOutcome.State.SUCCEEDED, TASK_ID, null), outcome);
        Task saved = repository.find(TASK_ID);
        assertEquals(TaskStatus.SUCCEEDED, saved.status());
        assertEquals(1, saved.attemptCount());
        assertEquals(1, saved.checkpoint().artifacts().size());
        assertEquals(URI, saved.checkpoint().artifacts().get(0).uri());
        assertEquals(List.of(Money.of("0.20", "CNY")), billing.settled);
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(TaskStatus.RUNNING, TaskStatus.SUCCEEDED), publisher.statuses);
        assertEquals(List.of("[]"), publisher.results);
        MediaAsset asset = singleAsset();
        assertEquals(TASK_ID, asset.taskId());
        assertEquals(CANVAS_ID, asset.canvasId());
        assertEquals(URI, asset.uri());
        assertEquals("image/png", asset.mediaType());
        assertEquals(1024L, asset.sizeBytes());
        assertEquals(NOW, asset.createdAt());
        String expected = saved.checkpoint().artifacts().get(0).sha256();
        assertEquals(expected, asset.sha256());
        assertTrue(expected.matches("[0-9a-f]{64}"));
    }

    @Test
    void generatesWithTheRecalledPromptAndRecordsTheExchange() {
        repository.put(task(0, Map.of("estimatedCost", "0.10")));
        channels.put(imageChannel("flux-1"));
        gateway.response = artifactResponse(null);
        memory.recalledPrompt = "# Persistent memory\nprefers warm gradients\n\n# Request\na red fox";

        TaskWorkerOutcome outcome = service(2, new ModelAdmissionLimiter(1, Clock.fixed(NOW, ZoneOffset.UTC)))
                .executeMedia(repository.task());

        assertEquals(TaskWorkerOutcome.State.SUCCEEDED, outcome.state());
        assertEquals(memory.recalledPrompt, gateway.lastPrompt);
        assertEquals(List.of(TASK_ID.value()), memory.recalledSessions);
        assertEquals(1, memory.remembered.size());
        assertTrue(memory.remembered.get(0).contains("a red fox"));
        assertTrue(memory.remembered.get(0).contains(URI));
    }

    @Test
    void retriesWhenRecallFailsWithoutInvokingTheProvider() {
        repository.put(task(0, Map.of("estimatedCost", "0.10")));
        channels.put(imageChannel("flux-1"));
        gateway.response = artifactResponse(null);
        memory.recallFailure = new IllegalStateException("kernel down");

        TaskWorkerOutcome outcome = service(3, new ModelAdmissionLimiter(1, Clock.fixed(NOW, ZoneOffset.UTC)))
                .executeMedia(repository.task());

        assertEquals(TaskWorkerOutcome.State.RETRY_SCHEDULED, outcome.state());
        assertEquals(TaskStatus.RETRYING, repository.find(TASK_ID).status());
        assertEquals(List.of(), gateway.invokedKeys);
        assertEquals(List.of(), memory.remembered);
    }

    @Test
    void retriesWhenRememberFailsWithoutSettling() {
        repository.put(task(0, Map.of("estimatedCost", "0.10")));
        channels.put(imageChannel("flux-1"));
        gateway.response = artifactResponse(null);
        memory.rememberFailure = new IllegalStateException("kernel down");

        TaskWorkerOutcome outcome = service(3, new ModelAdmissionLimiter(1, Clock.fixed(NOW, ZoneOffset.UTC)))
                .executeMedia(repository.task());

        assertEquals(TaskWorkerOutcome.State.RETRY_SCHEDULED, outcome.state());
        assertEquals(TaskStatus.RETRYING, repository.find(TASK_ID).status());
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of(), assets.saved);
        assertEquals(List.of(TaskStatus.RUNNING, TaskStatus.RETRYING), publisher.statuses);
    }

    @Test
    void settlesTheEstimateWhenTheProviderReportsNoCost() {
        repository.put(task(0, Map.of("estimatedCost", "0.10")));
        channels.put(imageChannel("flux-1"));
        gateway.response = artifactResponse(null);

        service(2, new ModelAdmissionLimiter(1, Clock.fixed(NOW, ZoneOffset.UTC)))
                .executeMedia(repository.task());

        assertEquals(List.of(Money.of("0.10", "CNY")), billing.settled);
    }

    @Test
    void retriesWhileAttemptsRemain() {
        repository.put(task(0, Map.of("estimatedCost", "0.10")));
        channels.put(imageChannel("flux-1"));
        gateway.failure = new IllegalStateException("provider reset");

        TaskWorkerOutcome outcome = service(3, new ModelAdmissionLimiter(1, Clock.fixed(NOW, ZoneOffset.UTC)))
                .executeMedia(repository.task());

        assertEquals(new TaskWorkerOutcome(TaskWorkerOutcome.State.RETRY_SCHEDULED, TASK_ID,
                Duration.ofSeconds(30)), outcome);
        assertEquals(TaskStatus.RETRYING, repository.find(TASK_ID).status());
        assertEquals(1, repository.find(TASK_ID).attemptCount());
        assertNull(repository.find(TASK_ID).failure());
        assertEquals(List.of(TASK_ID + "@PT30S"), scheduler.scheduled);
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(TaskStatus.RUNNING, TaskStatus.RETRYING), publisher.statuses);
        assertEquals(List.of(), assets.saved);
    }

    @Test
    void failsAndReleasesTheReservationWhenAttemptsAreExhausted() {
        repository.put(task(1, Map.of("estimatedCost", "0.10")));
        channels.put(imageChannel("flux-1"));
        gateway.failure = new IllegalStateException("provider rejected");

        TaskWorkerOutcome outcome = service(2, new ModelAdmissionLimiter(1, Clock.fixed(NOW, ZoneOffset.UTC)))
                .executeMedia(repository.task());

        assertEquals(new TaskWorkerOutcome(TaskWorkerOutcome.State.FAILED, TASK_ID, null), outcome);
        Task saved = repository.find(TASK_ID);
        assertEquals(TaskStatus.FAILED, saved.status());
        assertEquals("MEDIA_FAILED", saved.failure().code());
        assertEquals("Media generation failed", saved.failure().message());
        assertEquals(List.of(), scheduler.scheduled);
        assertEquals(List.of(TASK_ID), billing.released);
        assertEquals(List.of("MEDIA_FAILED:Media generation failed"), publisher.errors);
        assertEquals(List.of(TaskStatus.RUNNING, TaskStatus.FAILED), publisher.statuses);
    }

    @Test
    void skipsAnArtifactThatWasAlreadyRegisteredForTheTask() {
        Task pending = task(0, Map.of("estimatedCost", "0.10"));
        repository.put(pending);
        channels.put(imageChannel("flux-1"));
        gateway.response = artifactResponse(null);
        MediaTaskService service = service(2, new ModelAdmissionLimiter(1, Clock.fixed(NOW, ZoneOffset.UTC)));

        service.executeMedia(pending);
        repository.put(pending);
        service.executeMedia(pending);

        assertEquals(1, assets.saved.size());
    }

    @Test
    void discardsTheResultWhenTheTaskWasCancelledMidRun() {
        repository.put(task(0, Map.of("estimatedCost", "0.10")));
        channels.put(imageChannel("flux-1"));
        gateway.response = artifactResponse(null);
        gateway.onInvoke = () -> repository.put(repository.find(TASK_ID).withStatus(TaskStatus.CANCELLED));

        TaskWorkerOutcome outcome = service(2, new ModelAdmissionLimiter(1, Clock.fixed(NOW, ZoneOffset.UTC)))
                .executeMedia(repository.task());

        assertEquals(new TaskWorkerOutcome(TaskWorkerOutcome.State.CANCELLED, TASK_ID, null), outcome);
        assertEquals(List.of(), billing.settled);
        assertEquals(List.of(), billing.released);
        assertEquals(List.of(TaskStatus.RUNNING), publisher.statuses);
        assertEquals(List.of(), assets.saved);
    }

    @Test
    void rejectsTheRunWhenTheModelConcurrencyLimitIsReached() {
        repository.put(task(0, Map.of("estimatedCost", "0.10")));
        channels.put(imageChannel("flux-1"));
        gateway.response = artifactResponse(null);
        ModelAdmissionLimiter limiter = new ModelAdmissionLimiter(1, Clock.fixed(NOW, ZoneOffset.UTC));
        assertTrue(limiter.acquire("images:flux-1", Duration.ofMinutes(1)).isPresent());

        BizException exception = assertThrows(BizException.class,
                () -> service(2, limiter).executeMedia(repository.task()));

        assertEquals(TaskErrorCode.MODEL_ADMISSION_REJECTED, exception.errorCode());
        assertEquals(TaskStatus.PENDING, repository.find(TASK_ID).status());
        assertEquals(0, repository.find(TASK_ID).attemptCount());
        assertEquals(List.of(), gateway.invokedKeys);
        assertEquals(List.of(), billing.settled);
    }

    @Test
    void freesTheModelSlotAfterASuccessfulRun() {
        repository.put(task(0, Map.of("estimatedCost", "0.10")));
        channels.put(imageChannel("flux-1"));
        gateway.response = artifactResponse(null);
        ModelAdmissionLimiter limiter = new ModelAdmissionLimiter(1, Clock.fixed(NOW, ZoneOffset.UTC));

        service(2, limiter).executeMedia(repository.task());

        assertTrue(limiter.acquire("images:flux-1", Duration.ofMinutes(1)).isPresent());
    }

    @Test
    void rejectsAnUnsupportedCapability() {
        repository.put(task(0, Map.of("estimatedCost", "0.10", "capability", "llm")));

        BizException exception = assertThrows(BizException.class,
                () -> service(2, new ModelAdmissionLimiter(1, Clock.fixed(NOW, ZoneOffset.UTC)))
                        .executeMedia(repository.task()));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(List.of(), gateway.invokedKeys);
    }

    @Test
    void rejectsAModelThatNoEnabledChannelServes() {
        repository.put(task(0, Map.of("estimatedCost", "0.10", "modelId", "missing")));
        channels.put(imageChannel("flux-1"));

        BizException exception = assertThrows(BizException.class,
                () -> service(2, new ModelAdmissionLimiter(1, Clock.fixed(NOW, ZoneOffset.UTC)))
                        .executeMedia(repository.task()));

        assertEquals(TaskErrorCode.MEDIA_MODEL_UNAVAILABLE, exception.errorCode());
        assertEquals(List.of(), gateway.invokedKeys);
    }

    @Test
    void rejectsInvalidConstruction() {
        ModelAdmissionLimiter limiter = new ModelAdmissionLimiter(1, Clock.fixed(NOW, ZoneOffset.UTC));
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        FixedBackoff backoff = FixedBackoff.of(Duration.ofSeconds(30));

        assertThrows(BizException.class,
                () -> new MediaTaskService(null, channels, gateway, memory, assets, billing, publisher, limiter, clock,
                        backoff, scheduler, 2));
        assertThrows(BizException.class,
                () -> new MediaTaskService(repository, null, gateway, memory, assets, billing, publisher, limiter, clock,
                        backoff, scheduler, 2));
        assertThrows(BizException.class,
                () -> new MediaTaskService(repository, channels, null, memory, assets, billing, publisher, limiter,
                        clock, backoff, scheduler, 2));
        assertThrows(BizException.class,
                () -> new MediaTaskService(repository, channels, gateway, null, assets, billing, publisher, limiter,
                        clock, backoff, scheduler, 2));
        assertThrows(BizException.class,
                () -> new MediaTaskService(repository, channels, gateway, memory, null, billing, publisher, limiter,
                        clock, backoff, scheduler, 2));
        assertThrows(BizException.class,
                () -> new MediaTaskService(repository, channels, gateway, memory, assets, null, publisher, limiter,
                        clock, backoff, scheduler, 2));
        assertThrows(BizException.class,
                () -> new MediaTaskService(repository, channels, gateway, memory, assets, billing, null, limiter,
                        clock, backoff, scheduler, 2));
        assertThrows(BizException.class,
                () -> new MediaTaskService(repository, channels, gateway, memory, assets, billing, publisher, null,
                        clock, backoff, scheduler, 2));
        assertThrows(BizException.class,
                () -> new MediaTaskService(repository, channels, gateway, memory, assets, billing, publisher, limiter,
                        null, backoff, scheduler, 2));
        assertThrows(BizException.class,
                () -> new MediaTaskService(repository, channels, gateway, memory, assets, billing, publisher, limiter,
                        clock, null, scheduler, 2));
        assertThrows(BizException.class,
                () -> new MediaTaskService(repository, channels, gateway, memory, assets, billing, publisher, limiter,
                        clock, backoff, null, 2));
        assertThrows(BizException.class,
                () -> new MediaTaskService(repository, channels, gateway, memory, assets, billing, publisher, limiter,
                        clock, backoff, scheduler, 0));
    }

    @Test
    void detectsMediaTasksFromTheKindOption() {
        assertTrue(MediaTaskService.isMediaTask(task(0, Map.of("kind", "media"))));
        assertTrue(MediaTaskService.isMediaTask(task(0, Map.of("kind", " MEDIA "))));
        assertFalse(MediaTaskService.isMediaTask(task(0, Map.of("kind", "agent"))));
        assertFalse(MediaTaskService.isMediaTask(agentTask()));
    }

    private MediaTaskService service(int maxAttempts, ModelAdmissionLimiter limiter) {
        return new MediaTaskService(repository, channels, gateway, memory, assets, billing, publisher, limiter,
                Clock.fixed(NOW, ZoneOffset.UTC), FixedBackoff.of(Duration.ofSeconds(30)), scheduler, maxAttempts);
    }

    private static Task task(int attemptCount, Map<String, Object> overrides) {
        Map<String, Object> options = new HashMap<>();
        options.put("kind", "media");
        options.put("capability", "image");
        options.putAll(overrides);
        return new Task(TASK_ID, CANVAS_ID, 1, "a red fox", null, (String) options.remove("modelId"),
                options, TaskStatus.PENDING, null, null, attemptCount, NOW);
    }

    private static Task agentTask() {
        return new Task(TASK_ID, CANVAS_ID, 1, "a red fox", null, null, Map.of(), TaskStatus.PENDING, null, null, 0,
                NOW);
    }

    private static Channel imageChannel(String modelId) {
        return new Channel(Id.generate(), "images", true,
                List.of(new ChannelModel(modelId, ChannelCapability.IMAGE)));
    }

    private static ChannelResponse artifactResponse(ChannelCost cost) {
        return new ChannelResponse("a red fox", List.of(new GenerationArtifact(URI, "image/png",
                Map.of("sizeBytes", 1024))), List.of(), cost, ChannelUsage.empty(), Map.of());
    }

    private MediaAsset singleAsset() {
        assertEquals(1, assets.saved.size());
        return assets.saved.get(0);
    }

    private static final class InMemoryTaskRepository implements TaskRepository {

        private final Map<Id, Task> tasks = new HashMap<>();

        void put(Task task) {
            tasks.put(task.taskId(), task);
        }

        Task task() {
            return tasks.get(TASK_ID);
        }

        Task find(Id taskId) {
            return tasks.get(taskId);
        }

        @Override
        public Optional<Task> findById(Id taskId) {
            return Optional.ofNullable(tasks.get(taskId));
        }

        @Override
        public List<Task> findActiveByCanvas(Id canvasId) {
            return List.of();
        }

        @Override
        public PageResponse<Task> search(TaskSearchCriteria criteria, PageRequest page) {
            throw new AssertionError("search must not be called");
        }

        @Override
        public TaskStatusSummary summarize(Id canvasId) {
            throw new AssertionError("summarize must not be called");
        }

        @Override
        public void save(Task task) {
            tasks.put(task.taskId(), task);
        }
    }

    private static final class RecordingChannelRepository implements ChannelRepository {

        private final Map<ChannelCapability, List<Channel>> byCapability = new HashMap<>();

        void put(Channel channel) {
            byCapability.put(channel.models().get(0).capability(), List.of(channel));
        }

        @Override
        public Optional<Channel> findById(Id channelId) {
            throw new AssertionError("findById must not be called");
        }

        @Override
        public List<Channel> findByCapability(ChannelCapability capability) {
            return byCapability.getOrDefault(capability, List.of());
        }

        @Override
        public void save(Channel channel) {
            throw new AssertionError("save must not be called");
        }
    }

    private static final class RecordingChannelGateway implements ChannelGateway {

        private final List<String> invokedKeys = new ArrayList<>();
        private ChannelResponse response;
        private RuntimeException failure;
        private String lastPrompt;
        private Runnable onInvoke = () -> {
        };

        @Override
        public boolean supports(ChannelCapability capability) {
            return true;
        }

        @Override
        public ChannelResponse invoke(ChannelCapability capability, Channel channel, ChannelRequest request) {
            invokedKeys.add(channel.name() + ':' + request.modelId());
            lastPrompt = request.prompt();
            onInvoke.run();
            if (failure != null) {
                throw failure;
            }
            return response;
        }
    }

    private static final class RecordingMemoryKernel implements MemoryKernelGateway {

        private final List<String> recalledSessions = new ArrayList<>();
        private final List<String> remembered = new ArrayList<>();
        private String recalledPrompt;
        private RuntimeException recallFailure;
        private RuntimeException rememberFailure;

        @Override
        public String recall(String sessionId, String prompt) {
            if (recallFailure != null) {
                throw recallFailure;
            }
            recalledSessions.add(sessionId);
            return recalledPrompt == null ? prompt : recalledPrompt;
        }

        @Override
        public void remember(String sessionId, String userText, String assistantText) {
            if (rememberFailure != null) {
                throw rememberFailure;
            }
            remembered.add(sessionId + '|' + userText + '|' + assistantText);
        }
    }

    private static final class RecordingAssetRepository implements AssetRepository {

        private final Map<Id, MediaAsset> byId = new HashMap<>();
        private final List<MediaAsset> saved = new ArrayList<>();

        @Override
        public void save(MediaAsset asset) {
            byId.put(asset.assetId(), asset);
            saved.add(asset);
        }

        @Override
        public Optional<MediaAsset> findById(Id assetId) {
            return Optional.ofNullable(byId.get(assetId));
        }

        @Override
        public List<MediaAsset> findByTask(Id taskId) {
            return saved.stream().filter(asset -> asset.taskId().equals(taskId)).toList();
        }

        @Override
        public List<MediaAsset> findByCanvas(Id canvasId) {
            return saved.stream().filter(asset -> asset.canvasId().equals(canvasId)).toList();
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

    private static final class RecordingBilling implements BillingGateway {

        private final List<Money> settled = new ArrayList<>();
        private final List<Id> released = new ArrayList<>();

        @Override
        public Money balance() {
            throw new AssertionError("balance must not be called");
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

    private static final class RecordingPublisher implements TaskProgressPublisher {

        private final List<TaskStatus> statuses = new ArrayList<>();
        private final List<String> results = new ArrayList<>();
        private final List<String> errors = new ArrayList<>();

        @Override
        public void status(Id taskId, TaskStatus status) {
            statuses.add(status);
        }

        @Override
        public void progress(Id taskId, double percent, String message) {
            throw new AssertionError("progress must not be called");
        }

        @Override
        public void delta(Id taskId, AgentDeltaChannel channel, String delta) {
            throw new AssertionError("delta must not be called");
        }

        @Override
        public void result(Id taskId, List<Operation> operations) {
            results.add(operations.toString());
        }

        @Override
        public void error(Id taskId, String code, String message) {
            errors.add(code + ":" + message);
        }
    }

    private static final class RecordingScheduler implements DelayedTaskScheduler {

        private final List<String> scheduled = new ArrayList<>();

        @Override
        public void schedule(Id taskId, Duration delay) {
            scheduled.add(taskId + "@" + delay);
        }

        @Override
        public List<Id> pollDue(int limit) {
            throw new AssertionError("pollDue must not be called");
        }

        @Override
        public void clear(Id taskId) {
            throw new AssertionError("clear must not be called");
        }
    }
}
