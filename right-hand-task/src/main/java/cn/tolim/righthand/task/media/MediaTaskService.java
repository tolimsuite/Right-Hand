package cn.tolim.righthand.task.media;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.money.Money;
import cn.tolim.righthand.communal.retry.BackoffPolicy;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelCost;
import cn.tolim.righthand.domain.channel.ChannelGateway;
import cn.tolim.righthand.domain.channel.ChannelInvocation;
import cn.tolim.righthand.domain.channel.ChannelInvocationRepository;
import cn.tolim.righthand.domain.channel.ChannelRepository;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelResponse;
import cn.tolim.righthand.domain.channel.GenerationArtifact;
import cn.tolim.righthand.domain.memory.MemoryKernelGateway;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.CheckpointArtifact;
import cn.tolim.righthand.domain.task.DelayedTaskScheduler;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskCheckpoint;
import cn.tolim.righthand.domain.task.TaskFailure;
import cn.tolim.righthand.domain.task.TaskRepository;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import cn.tolim.righthand.task.worker.TaskWorkerOutcome;
import cn.tolim.righthand.task.approval.ApprovalExecutionService;
import cn.tolim.righthand.task.error.TaskErrorCode;

// Ported from Toonflow (MIT), apps/server/src/utils/media/tasks.ts
public final class MediaTaskService {

    static final String KIND_OPTION = "kind";
    static final String MEDIA_KIND = "media";
    static final String MEDIA_ASYNC_KIND = "media-async";
    static final String CAPABILITY_OPTION = "capability";

    private static final String SHA256_METADATA = "sha256";
    private static final String SIZE_BYTES_METADATA = "sizeBytes";
    private static final Logger LOGGER = System.getLogger(MediaTaskService.class.getName());
    private static final String PROVIDER_ERROR_CODE = "PROVIDER_ERROR";
    // A lease outlives a slow provider call but still frees the slot when a worker dies without releasing it.
    private static final Duration LEASE_TTL = Duration.ofMinutes(10);
    private static final double SUBMITTED_PROGRESS_PERCENT = 10.0;
    private static final String SUBMITTED_PROGRESS_MESSAGE = "provider task submitted";
    private static final TaskFailure MEDIA_FAILURE = new TaskFailure("MEDIA_FAILED", "Media generation failed");
    private static final TaskFailure ASYNC_CAPABILITY_UNSUPPORTED = new TaskFailure("MEDIA_ASYNC_UNSUPPORTED",
            "Provider-hosted async media requires the video capability");

    private final TaskRepository repository;
    private final ChannelRepository channelRepository;
    private final ChannelGateway channelGateway;
    private final ChannelInvocationRepository invocationRepository;
    private final MemoryKernelGateway memoryKernel;
    private final AssetRepository assetRepository;
    private final BillingGateway billingGateway;
    private final TaskProgressPublisher progressPublisher;
    private final ModelAdmissionLimiter admissionLimiter;
    private final Clock clock;
    private final BackoffPolicy backoffPolicy;
    private final DelayedTaskScheduler scheduler;
    private final ProviderPollingService providerPollingService;
    private final Duration providerPollInterval;
    private final int maxAttempts;

    public MediaTaskService(TaskRepository repository, ChannelRepository channelRepository,
                            ChannelGateway channelGateway, ChannelInvocationRepository invocationRepository,
                            MemoryKernelGateway memoryKernel,
                            AssetRepository assetRepository, BillingGateway billingGateway,
                            TaskProgressPublisher progressPublisher, ModelAdmissionLimiter admissionLimiter,
                            Clock clock, BackoffPolicy backoffPolicy, DelayedTaskScheduler scheduler,
                            ProviderPollingService providerPollingService, Duration providerPollInterval,
                            int maxAttempts) {
        this.repository = Validate.notNull(repository, "repository");
        this.channelRepository = Validate.notNull(channelRepository, "channelRepository");
        this.channelGateway = Validate.notNull(channelGateway, "channelGateway");
        this.invocationRepository = Validate.notNull(invocationRepository, "invocationRepository");
        this.memoryKernel = Validate.notNull(memoryKernel, "memoryKernel");
        this.assetRepository = Validate.notNull(assetRepository, "assetRepository");
        this.billingGateway = Validate.notNull(billingGateway, "billingGateway");
        this.progressPublisher = Validate.notNull(progressPublisher, "progressPublisher");
        this.admissionLimiter = Validate.notNull(admissionLimiter, "admissionLimiter");
        this.clock = Validate.notNull(clock, "clock");
        this.backoffPolicy = Validate.notNull(backoffPolicy, "backoffPolicy");
        this.scheduler = Validate.notNull(scheduler, "scheduler");
        this.providerPollingService = Validate.notNull(providerPollingService, "providerPollingService");
        Validate.notNull(providerPollInterval, "providerPollInterval");
        Validate.isTrue(!providerPollInterval.isZero() && !providerPollInterval.isNegative(),
                CommunalErrorCode.INVALID_ARGUMENT, "providerPollInterval");
        this.providerPollInterval = providerPollInterval;
        this.maxAttempts = Validate.range(maxAttempts, "maxAttempts", 1, Integer.MAX_VALUE);
    }

    public static boolean isMediaTask(Task task) {
        Validate.notNull(task, "task");
        Object kind = task.options().get(KIND_OPTION);
        if (kind == null) {
            return false;
        }
        String value = String.valueOf(kind).strip();
        return MEDIA_KIND.equalsIgnoreCase(value) || MEDIA_ASYNC_KIND.equalsIgnoreCase(value);
    }

    public static boolean isAsyncMediaTask(Task task) {
        Validate.notNull(task, "task");
        Object kind = task.options().get(KIND_OPTION);
        return kind != null && MEDIA_ASYNC_KIND.equalsIgnoreCase(String.valueOf(kind).strip());
    }

    public static boolean supportsAsync(ChannelCapability capability) {
        // A provider-hosted job only exists for the asynchronous video protocol.
        return capability == ChannelCapability.VIDEO;
    }

    public TaskWorkerOutcome executeMedia(Task task) {
        Validate.notNull(task, "task");
        if (isAsyncMediaTask(task)) {
            return executeAsyncMedia(task);
        }
        ChannelCapability capability;
        Channel channel;
        try {
            capability = requireCapability(task);
            channel = requireChannel(capability, task.modelId());
        } catch (BizException routing) {
            // A task whose routing is broken must fail through the retry budget instead of wedging the queue.
            return failed(task.withAttempt().withStatus(TaskStatus.RUNNING));
        }
        Money estimate = ApprovalExecutionService.estimateOf(task);
        String modelId = task.modelId() == null ? channel.models().get(0).modelId() : task.modelId();
        String modelKey = channel.name() + ':' + modelId;
        Optional<ModelAdmissionLimiter.Lease> lease = admissionLimiter.acquire(modelKey, LEASE_TTL);
        if (lease.isEmpty()) {
            throw new BizException(TaskErrorCode.MODEL_ADMISSION_REJECTED, modelKey);
        }
        try {
            Task running = task.withAttempt().withStatus(TaskStatus.RUNNING);
            repository.save(running);
            progressPublisher.status(running.taskId(), TaskStatus.RUNNING);
            String generationPrompt;
            try {
                generationPrompt = memoryKernel.recall(running.taskId().value(), running.prompt());
            } catch (RuntimeException ignored) {
                return failed(running);
            }
            Instant startedAt = clock.instant();
            ChannelResponse response;
            try {
                response = channelGateway.invoke(capability, channel,
                        new ChannelRequest(modelId, generationPrompt, running.options()));
            } catch (RuntimeException providerFailure) {
                recordInvocation(running, capability, channel, modelId, startedAt, false,
                        failureCode(providerFailure));
                return failed(running);
            }
            recordInvocation(running, capability, channel, modelId, startedAt, true, null);
            if (isCancelled(running.taskId())) {
                // The canceller already released the reservation and published; the media result is discarded.
                return new TaskWorkerOutcome(TaskWorkerOutcome.State.CANCELLED, running.taskId(), null);
            }
            return succeeded(running, response, estimate);
        } finally {
            admissionLimiter.release(lease.get());
        }
    }

    private void recordInvocation(Task task, ChannelCapability capability, Channel channel, String modelId,
                                  Instant startedAt, boolean success, String errorCode) {
        Instant recordedAt = clock.instant();
        recordSafely(invocationRepository, new ChannelInvocation(Id.generate(), channel.name(), modelId, capability,
                task.taskId(), success, Math.max(0L, Duration.between(startedAt, recordedAt).toMillis()), errorCode,
                recordedAt));
    }

    static void recordSafely(ChannelInvocationRepository repository, ChannelInvocation invocation) {
        try {
            repository.record(invocation);
        } catch (RuntimeException failure) {
            // Invocation telemetry is a side effect of the task; a failed write must not change the task outcome.
            LOGGER.log(Level.WARNING, "channel invocation record failed channel={0} task={1} error={2}",
                    invocation.channelName(), invocation.taskId().value(), failure);
        }
    }

    static String failureCode(RuntimeException failure) {
        return failure instanceof BizException biz ? biz.code() : PROVIDER_ERROR_CODE;
    }

    private TaskWorkerOutcome failed(Task task) {
        Validate.notNull(task, "task");
        if (task.attemptCount() < maxAttempts) {
            Duration delay = backoffPolicy.delay(task.attemptCount());
            repository.save(task.withStatus(TaskStatus.RETRYING));
            scheduler.schedule(task.taskId(), delay);
            progressPublisher.status(task.taskId(), TaskStatus.RETRYING);
            return new TaskWorkerOutcome(TaskWorkerOutcome.State.RETRY_SCHEDULED, task.taskId(), delay);
        }
        return failTerminal(task, MEDIA_FAILURE);
    }

    private TaskWorkerOutcome failTerminal(Task running, TaskFailure failure) {
        repository.save(running.fail(failure));
        // Only a terminal failure releases the reservation, the same rule the agent path follows.
        billingGateway.release(running.taskId());
        progressPublisher.error(running.taskId(), failure.code(), failure.message());
        progressPublisher.status(running.taskId(), TaskStatus.FAILED);
        return new TaskWorkerOutcome(TaskWorkerOutcome.State.FAILED, running.taskId(), null);
    }

    private TaskWorkerOutcome executeAsyncMedia(Task task) {
        ChannelCapability capability;
        Channel channel;
        try {
            capability = requireCapability(task);
            if (!supportsAsync(capability)) {
                // Retrying cannot repair a provider-hosted job for a synchronous capability.
                return failTerminal(task.withAttempt().withStatus(TaskStatus.RUNNING), ASYNC_CAPABILITY_UNSUPPORTED);
            }
            channel = requireChannel(capability, task.modelId());
        } catch (BizException routing) {
            return failed(task.withAttempt().withStatus(TaskStatus.RUNNING));
        }
        if (ProviderPollingService.hasProviderTask(task)) {
            return pollProvider(task);
        }
        String modelId = task.modelId() == null ? channel.models().get(0).modelId() : task.modelId();
        String modelKey = channel.name() + ':' + modelId;
        Optional<ModelAdmissionLimiter.Lease> lease = admissionLimiter.acquire(modelKey, LEASE_TTL);
        if (lease.isEmpty()) {
            throw new BizException(TaskErrorCode.MODEL_ADMISSION_REJECTED, modelKey);
        }
        try {
            Task running = task.withAttempt().withStatus(TaskStatus.RUNNING);
            repository.save(running);
            progressPublisher.status(running.taskId(), TaskStatus.RUNNING);
            Task parked;
            String generationPrompt;
            try {
                generationPrompt = memoryKernel.recall(running.taskId().value(), running.prompt());
            } catch (RuntimeException ignored) {
                return failed(running);
            }
            try {
                parked = providerPollingService.submit(running, channel,
                        new ChannelRequest(modelId, generationPrompt, running.options()));
            } catch (RuntimeException ignored) {
                return failed(running);
            }
            if (isCancelled(running.taskId())) {
                providerPollingService.cancelRemote(parked);
                return new TaskWorkerOutcome(TaskWorkerOutcome.State.CANCELLED, running.taskId(), null);
            }
            repository.save(parked);
            progressPublisher.progress(running.taskId(), SUBMITTED_PROGRESS_PERCENT, SUBMITTED_PROGRESS_MESSAGE);
            scheduler.schedule(running.taskId(), providerPollInterval);
            return new TaskWorkerOutcome(TaskWorkerOutcome.State.RETRY_SCHEDULED, running.taskId(),
                    providerPollInterval);
        } finally {
            admissionLimiter.release(lease.get());
        }
    }

    private TaskWorkerOutcome pollProvider(Task task) {
        Task polled;
        try {
            polled = providerPollingService.poll(task);
        } catch (RuntimeException failure) {
            // A provider or memory-kernel failure keeps the task running; the next wake-up polls again.
            scheduler.schedule(task.taskId(), providerPollInterval);
            return new TaskWorkerOutcome(TaskWorkerOutcome.State.RETRY_SCHEDULED, task.taskId(),
                    providerPollInterval);
        }
        return switch (polled.status()) {
            case SUCCEEDED -> new TaskWorkerOutcome(TaskWorkerOutcome.State.SUCCEEDED, task.taskId(), null);
            case FAILED -> new TaskWorkerOutcome(TaskWorkerOutcome.State.FAILED, task.taskId(), null);
            case CANCELLED -> new TaskWorkerOutcome(TaskWorkerOutcome.State.CANCELLED, task.taskId(), null);
            case RETRYING -> {
                Duration delay = backoffPolicy.delay(polled.attemptCount());
                scheduler.schedule(task.taskId(), delay);
                yield new TaskWorkerOutcome(TaskWorkerOutcome.State.RETRY_SCHEDULED, task.taskId(), delay);
            }
            case PENDING, RUNNING -> {
                scheduler.schedule(task.taskId(), providerPollInterval);
                yield new TaskWorkerOutcome(TaskWorkerOutcome.State.RETRY_SCHEDULED, task.taskId(),
                        providerPollInterval);
            }
        };
    }

    private TaskWorkerOutcome succeeded(Task running, ChannelResponse response, Money estimate) {
        try {
            memoryKernel.remember(running.taskId().value(), running.prompt(), artifactSummary(response.artifacts()));
        } catch (RuntimeException ignored) {
            // A generation that cannot be written back retries so the memory kernel stays authoritative.
            return failed(running);
        }
        Task finished = running.withCheckpoint(checkpointOf(response)).withStatus(TaskStatus.SUCCEEDED);
        repository.save(finished);
        registerArtifacts(finished, response.artifacts());
        // Media providers report the real cost; the estimate only covers providers that stay silent.
        billingGateway.settle(finished.taskId(), actualCostOf(response, estimate));
        progressPublisher.result(finished.taskId(), List.of());
        progressPublisher.status(finished.taskId(), TaskStatus.SUCCEEDED);
        return new TaskWorkerOutcome(TaskWorkerOutcome.State.SUCCEEDED, finished.taskId(), null);
    }

    private TaskCheckpoint checkpointOf(ChannelResponse response) {
        List<CheckpointArtifact> artifacts = response.artifacts().stream()
                .map(artifact -> new CheckpointArtifact(artifact.uri(), fingerprint(artifact), sizeBytes(artifact)))
                .toList();
        return new TaskCheckpoint(List.of(), artifacts, null, clock.instant());
    }

    private void registerArtifacts(Task task, List<GenerationArtifact> artifacts) {
        // A redelivered success must not register the same provider artifact twice, so known uri+fingerprint pairs are skipped.
        List<MediaAsset> registered = assetRepository.findByTask(task.taskId());
        for (GenerationArtifact artifact : artifacts) {
            String fingerprint = fingerprint(artifact);
            boolean known = registered.stream().anyMatch(asset -> asset.uri().equals(artifact.uri())
                    && Objects.equals(fingerprint, asset.sha256()));
            if (known) {
                continue;
            }
            assetRepository.save(new MediaAsset(Id.generate(), task.taskId(), task.canvasId(), artifact.uri(),
                    artifact.mediaType(), sizeBytes(artifact), null, null, null, fingerprint, clock.instant()));
        }
    }

    private static Money actualCostOf(ChannelResponse response, Money estimate) {
        ChannelCost cost = response.cost();
        return cost == null ? estimate : cost.actual();
    }

    static String artifactSummary(List<GenerationArtifact> artifacts) {
        if (artifacts.isEmpty()) {
            return "Media task succeeded without artifacts";
        }
        return artifacts.stream()
                .map(artifact -> artifact.mediaType() + " " + artifact.uri())
                .collect(Collectors.joining("\n"));
    }

    private static long sizeBytes(GenerationArtifact artifact) {
        Object declared = artifact.metadata().get(SIZE_BYTES_METADATA);
        return declared instanceof Number number ? number.longValue() : 0L;
    }

    private static String fingerprint(GenerationArtifact artifact) {
        Object declared = artifact.metadata().get(SHA256_METADATA);
        // Providers that publish their own digest are deduplicated on it; the rest fall back to the uri digest.
        return declared == null ? sha256(artifact.uri()) : sha256(String.valueOf(declared));
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private boolean isCancelled(Id taskId) {
        return repository.findById(taskId)
                .map(current -> current.status() == TaskStatus.CANCELLED)
                .orElse(false);
    }

    private Channel requireChannel(ChannelCapability capability, String modelId) {
        return channelRepository.findByCapability(capability).stream()
                .filter(Channel::enabled)
                .filter(channel -> modelId == null || channel.models().stream()
                        .anyMatch(model -> model.modelId().equals(modelId)))
                .findFirst()
                .orElseThrow(() -> new BizException(TaskErrorCode.MEDIA_MODEL_UNAVAILABLE,
                        modelId == null ? capability.code() : modelId));
    }

    private static ChannelCapability requireCapability(Task task) {
        Object raw = task.options().get(CAPABILITY_OPTION);
        if (raw == null) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, CAPABILITY_OPTION);
        }
        ChannelCapability capability = ChannelCapability.fromCode(String.valueOf(raw));
        if (capability == ChannelCapability.LLM) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, CAPABILITY_OPTION);
        }
        return capability;
    }
}
