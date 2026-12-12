package cn.tolim.righthand.task.media;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.channel.AsyncChannelGateway;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelCost;
import cn.tolim.righthand.domain.channel.ChannelInvocation;
import cn.tolim.righthand.domain.channel.ChannelInvocationRepository;
import cn.tolim.righthand.domain.channel.ChannelRepository;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelResponse;
import cn.tolim.righthand.domain.channel.ChannelTaskState;
import cn.tolim.righthand.domain.channel.GenerationArtifact;
import cn.tolim.righthand.domain.memory.MemoryKernelGateway;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.CheckpointArtifact;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskCheckpoint;
import cn.tolim.righthand.domain.task.TaskFailure;
import cn.tolim.righthand.domain.task.TaskRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import cn.tolim.righthand.task.approval.ApprovalExecutionService;
import cn.tolim.righthand.task.error.TaskErrorCode;

// Ported from Toonflow (MIT), apps/server/src/utils/media/tasks.ts (provider task resume).
public final class ProviderPollingService {

    private static final String KIND_OPTION = "kind";
    private static final String MEDIA_ASYNC_KIND = "media-async";
    private static final String SHA256_METADATA = "sha256";
    private static final String SIZE_BYTES_METADATA = "sizeBytes";
    private static final Pattern SHA256 = Pattern.compile("^[a-f0-9]{64}$");
    private static final long UNKNOWN_ARTIFACT_SIZE = 0L;
    private static final double RUNNING_PROGRESS_PERCENT = 50.0;
    private static final String RUNNING_PROGRESS_MESSAGE = "provider task running";
    private static final int DEFAULT_MAX_ATTEMPTS = 5;
    private static final Duration DEFAULT_POLL_TIMEOUT = Duration.ofMinutes(30);
    private static final TaskFailure PROVIDER_TIMEOUT = new TaskFailure("PROVIDER_TIMEOUT",
            "Provider task did not finish before the timeout");

    private final TaskRepository taskRepository;
    private final ChannelRepository channelRepository;
    private final AsyncChannelGateway channelGateway;
    private final ChannelInvocationRepository invocationRepository;
    private final AssetRepository assetRepository;
    private final BillingGateway billingGateway;
    private final TaskProgressPublisher progressPublisher;
    private final MemoryKernelGateway memoryKernel;
    private final Clock clock;
    private final int maxAttempts;
    private final Duration pollTimeout;

    public ProviderPollingService(TaskRepository taskRepository, ChannelRepository channelRepository,
                                  AsyncChannelGateway channelGateway,
                                  ChannelInvocationRepository invocationRepository,
                                  AssetRepository assetRepository, BillingGateway billingGateway,
                                  TaskProgressPublisher progressPublisher, MemoryKernelGateway memoryKernel,
                                  Clock clock) {
        this(taskRepository, channelRepository, channelGateway, invocationRepository, assetRepository,
                billingGateway, progressPublisher, memoryKernel, clock, DEFAULT_MAX_ATTEMPTS, DEFAULT_POLL_TIMEOUT);
    }

    public ProviderPollingService(TaskRepository taskRepository, ChannelRepository channelRepository,
                                  AsyncChannelGateway channelGateway,
                                  ChannelInvocationRepository invocationRepository,
                                  AssetRepository assetRepository, BillingGateway billingGateway,
                                  TaskProgressPublisher progressPublisher, MemoryKernelGateway memoryKernel,
                                  Clock clock, int maxAttempts) {
        this(taskRepository, channelRepository, channelGateway, invocationRepository, assetRepository,
                billingGateway, progressPublisher, memoryKernel, clock, maxAttempts, DEFAULT_POLL_TIMEOUT);
    }

    public ProviderPollingService(TaskRepository taskRepository, ChannelRepository channelRepository,
                                  AsyncChannelGateway channelGateway,
                                  ChannelInvocationRepository invocationRepository,
                                  AssetRepository assetRepository, BillingGateway billingGateway,
                                  TaskProgressPublisher progressPublisher, MemoryKernelGateway memoryKernel,
                                  Clock clock, int maxAttempts, Duration pollTimeout) {
        this.taskRepository = Validate.notNull(taskRepository, "taskRepository");
        this.channelRepository = Validate.notNull(channelRepository, "channelRepository");
        this.channelGateway = Validate.notNull(channelGateway, "channelGateway");
        this.invocationRepository = Validate.notNull(invocationRepository, "invocationRepository");
        this.assetRepository = Validate.notNull(assetRepository, "assetRepository");
        this.billingGateway = Validate.notNull(billingGateway, "billingGateway");
        this.progressPublisher = Validate.notNull(progressPublisher, "progressPublisher");
        this.memoryKernel = Validate.notNull(memoryKernel, "memoryKernel");
        this.clock = Validate.notNull(clock, "clock");
        this.maxAttempts = Validate.range(maxAttempts, "maxAttempts", 1, Integer.MAX_VALUE);
        Validate.notNull(pollTimeout, "pollTimeout");
        Validate.isTrue(!pollTimeout.isZero() && !pollTimeout.isNegative(), CommunalErrorCode.INVALID_ARGUMENT,
                "pollTimeout");
        this.pollTimeout = pollTimeout;
    }

    public Task submit(Task task, Channel channel, ChannelRequest request) {
        Validate.notNull(task, "task");
        Validate.notNull(channel, "channel");
        Validate.notNull(request, "request");
        Instant startedAt = clock.instant();
        String providerTaskId;
        try {
            providerTaskId = channelGateway.submit(channel, request);
        } catch (RuntimeException failure) {
            record(task, channel, modelId(channel, request.modelId()), startedAt, false,
                    MediaTaskService.failureCode(failure));
            throw failure;
        }
        TaskCheckpoint checkpoint = task.checkpoint();
        // The resume token carries the resolved channel name so a redelivered poll reaches the same provider.
        return task.withCheckpoint(new TaskCheckpoint(List.of(providerTaskId),
                checkpoint == null ? List.of() : checkpoint.artifacts(), channel.name(), clock.instant()));
    }

    public Task poll(Task task) {
        Validate.notNull(task, "task");
        Optional<String> providerTaskId = providerTaskId(task);
        if (!isMediaAsync(task) || task.status() != TaskStatus.RUNNING || providerTaskId.isEmpty()) {
            return task;
        }
        if (pollExpired(task)) {
            findChannel(task).ifPresent(channel -> record(task, channel, false, PROVIDER_TIMEOUT.code()));
            return fail(task, PROVIDER_TIMEOUT);
        }
        Channel channel = requireChannel(task);
        ChannelTaskState state = channelGateway.poll(channel, providerTaskId.get());
        return switch (state.status()) {
            case PENDING -> task;
            case RUNNING -> publishRunning(task);
            case SUCCEEDED -> {
                record(task, channel, true, null);
                yield succeed(task, state.result());
            }
            case FAILED -> {
                record(task, channel, false, state.failureCode());
                yield fail(task, new TaskFailure(state.failureCode(), state.failureMessage()));
            }
            case CANCELLED -> cancel(task);
        };
    }

    public void cancelRemote(Task task) {
        Validate.notNull(task, "task");
        Optional<String> providerTaskId = providerTaskId(task);
        if (!isMediaAsync(task) || providerTaskId.isEmpty()) {
            return;
        }
        Optional<Channel> channel = findChannel(task);
        if (channel.isEmpty()) {
            return;
        }
        try {
            channelGateway.cancel(channel.get(), providerTaskId.get());
        } catch (BizException exception) {
            // The local cancellation already owns the outcome; an unreachable provider must not veto it.
        }
    }

    public static boolean hasProviderTask(Task task) {
        Validate.notNull(task, "task");
        return providerTaskId(task).isPresent();
    }

    private boolean pollExpired(Task task) {
        return task.checkpoint().updatedAt().plus(pollTimeout).isBefore(clock.instant());
    }

    private Task publishRunning(Task task) {
        progressPublisher.progress(task.taskId(), RUNNING_PROGRESS_PERCENT, RUNNING_PROGRESS_MESSAGE);
        return task;
    }

    private Task succeed(Task task, ChannelResponse result) {
        Task finished = task.withCheckpoint(updatedCheckpoint(task.checkpoint(), result))
                .withStatus(TaskStatus.SUCCEEDED);
        memoryKernel.remember(task.taskId().value(), task.prompt(), MediaTaskService.artifactSummary(result.artifacts()));
        taskRepository.save(finished);
        registerArtifacts(finished, result.artifacts());
        billingGateway.settle(task.taskId(), actualCost(task, result));
        progressPublisher.result(task.taskId(), List.of());
        progressPublisher.status(task.taskId(), TaskStatus.SUCCEEDED);
        return finished;
    }

    private Task fail(Task task, TaskFailure failure) {
        if (task.attemptCount() < maxAttempts) {
            // A provider failure keeps the reservation, matching the worker retry semantics.
            Task retrying = task.withCheckpoint(withoutProviderTask(task.checkpoint()))
                    .withStatus(TaskStatus.RETRYING);
            taskRepository.save(retrying);
            progressPublisher.status(task.taskId(), TaskStatus.RETRYING);
            return retrying;
        }
        Task failed = task.fail(failure);
        taskRepository.save(failed);
        billingGateway.release(task.taskId());
        progressPublisher.error(task.taskId(), failure.code(), failure.message());
        progressPublisher.status(task.taskId(), TaskStatus.FAILED);
        return failed;
    }

    private Task cancel(Task task) {
        Task cancelled = task.withStatus(TaskStatus.CANCELLED);
        taskRepository.save(cancelled);
        billingGateway.release(task.taskId());
        progressPublisher.status(task.taskId(), TaskStatus.CANCELLED);
        return cancelled;
    }

    private void record(Task task, Channel channel, boolean success, String errorCode) {
        TaskCheckpoint checkpoint = task.checkpoint();
        record(task, channel, modelId(channel, task.modelId()),
                checkpoint == null ? clock.instant() : checkpoint.updatedAt(), success, errorCode);
    }

    private void record(Task task, Channel channel, String modelId, Instant startedAt, boolean success,
                        String errorCode) {
        Instant recordedAt = clock.instant();
        MediaTaskService.recordSafely(invocationRepository,
                new ChannelInvocation(Id.generate(), channel.name(), modelId, capabilityOf(channel, modelId),
                        task.taskId(), success, Math.max(0L, Duration.between(startedAt, recordedAt).toMillis()),
                        errorCode, recordedAt));
    }

    private static String modelId(Channel channel, String requested) {
        return requested == null ? channel.models().get(0).modelId() : requested;
    }

    private static ChannelCapability capabilityOf(Channel channel, String modelId) {
        return channel.models().stream()
                .filter(model -> model.modelId().equals(modelId))
                .map(model -> model.capability())
                .findFirst()
                .orElse(channel.models().get(0).capability());
    }

    private TaskCheckpoint updatedCheckpoint(TaskCheckpoint checkpoint, ChannelResponse result) {
        List<CheckpointArtifact> artifacts = new ArrayList<>(checkpoint.artifacts());
        Set<String> knownUris = new HashSet<>();
        checkpoint.artifacts().forEach(artifact -> knownUris.add(artifact.uri()));
        for (GenerationArtifact artifact : result.artifacts()) {
            Optional<CheckpointArtifact> next = checkpointArtifact(artifact);
            if (next.isPresent() && knownUris.add(next.get().uri())) {
                artifacts.add(next.get());
            }
        }
        return new TaskCheckpoint(checkpoint.providerTaskIds(), artifacts, checkpoint.resumeToken(), clock.instant());
    }

    // A retry resubmits the provider request, so the stale provider task id must not be polled again.
    private TaskCheckpoint withoutProviderTask(TaskCheckpoint checkpoint) {
        return new TaskCheckpoint(List.of(), checkpoint.artifacts(), checkpoint.resumeToken(), clock.instant());
    }

    private static Optional<CheckpointArtifact> checkpointArtifact(GenerationArtifact artifact) {
        String sha256 = sha256(artifact.metadata());
        return sha256 == null ? Optional.empty()
                : Optional.of(new CheckpointArtifact(artifact.uri(), sha256, sizeBytes(artifact.metadata())));
    }

    private void registerArtifacts(Task task, List<GenerationArtifact> artifacts) {
        if (artifacts.isEmpty()) {
            return;
        }
        // Checkpoint files become task assets exactly once; a redelivered artifact is skipped by uri.
        Set<String> knownUris = new HashSet<>();
        for (MediaAsset asset : assetRepository.findByTask(task.taskId())) {
            knownUris.add(asset.uri());
        }
        for (GenerationArtifact artifact : artifacts) {
            if (!knownUris.add(artifact.uri())) {
                continue;
            }
            Long size = sizeBytes(artifact.metadata());
            assetRepository.save(new MediaAsset(Id.generate(), task.taskId(), task.canvasId(), artifact.uri(),
                    artifact.mediaType(), size == null ? UNKNOWN_ARTIFACT_SIZE : size, null, null, null,
                    sha256(artifact.metadata()), clock.instant()));
        }
    }

    private Money actualCost(Task task, ChannelResponse result) {
        ChannelCost cost = result.cost();
        return cost == null ? ApprovalExecutionService.estimateOf(task) : cost.actual();
    }

    private Channel requireChannel(Task task) {
        return findChannel(task)
                .orElseThrow(() -> new BizException(TaskErrorCode.CHANNEL_NOT_FOUND, channelReference(task)));
    }

    private Optional<Channel> findChannel(Task task) {
        String resumeChannel = resumeChannel(task);
        if (resumeChannel != null) {
            Optional<Channel> named = channelNamed(resumeChannel);
            if (named.isPresent()) {
                return named;
            }
        }
        for (ChannelCapability capability : ChannelCapability.values()) {
            for (Channel channel : channelRepository.findByCapability(capability)) {
                if (matches(channel, task)) {
                    return Optional.of(channel);
                }
            }
        }
        return Optional.empty();
    }

    private Optional<Channel> channelNamed(String name) {
        for (ChannelCapability capability : ChannelCapability.values()) {
            for (Channel channel : channelRepository.findByCapability(capability)) {
                if (channel.name().equals(name)) {
                    return Optional.of(channel);
                }
            }
        }
        return Optional.empty();
    }

    private static String resumeChannel(Task task) {
        TaskCheckpoint checkpoint = task.checkpoint();
        return checkpoint == null ? null : checkpoint.resumeToken();
    }

    private static boolean matches(Channel channel, Task task) {
        if (task.providerId() != null && !channel.name().equals(task.providerId())) {
            return false;
        }
        if (task.modelId() != null) {
            return channel.models().stream().anyMatch(model -> model.modelId().equals(task.modelId()));
        }
        return task.providerId() != null;
    }

    private static String channelReference(Task task) {
        return task.providerId() == null ? String.valueOf(task.modelId()) : task.providerId();
    }

    private static boolean isMediaAsync(Task task) {
        Object kind = task.options().get(KIND_OPTION);
        return kind != null && MEDIA_ASYNC_KIND.equals(kind.toString().strip());
    }

    private static Optional<String> providerTaskId(Task task) {
        TaskCheckpoint checkpoint = task.checkpoint();
        if (checkpoint == null || checkpoint.providerTaskIds().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(checkpoint.providerTaskIds().get(0));
    }

    private static String sha256(Map<String, Object> metadata) {
        Object value = metadata.get(SHA256_METADATA);
        if (value instanceof String text && SHA256.matcher(text).matches()) {
            return text;
        }
        return null;
    }

    private static Long sizeBytes(Map<String, Object> metadata) {
        Object value = metadata.get(SIZE_BYTES_METADATA);
        if (value instanceof Number number && number.longValue() >= 0) {
            return number.longValue();
        }
        return null;
    }
}
