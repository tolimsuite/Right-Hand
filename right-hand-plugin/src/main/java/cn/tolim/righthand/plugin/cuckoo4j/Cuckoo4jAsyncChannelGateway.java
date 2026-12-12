package cn.tolim.righthand.plugin.cuckoo4j;

import cn.tolim.cuckoo4j.contract.error.ProviderException;
import cn.tolim.cuckoo4j.contract.generation.GenerationTask;
import cn.tolim.cuckoo4j.contract.generation.ProviderFailure;
import cn.tolim.cuckoo4j.contract.generation.VideoGenerationRequest;
import cn.tolim.cuckoo4j.contract.intent.VideoFormat;
import cn.tolim.cuckoo4j.contract.provider.MediaProvider;
import cn.tolim.cuckoo4j.contract.provider.ProviderRegistry;
import cn.tolim.cuckoo4j.contract.provider.VideoProvider;
import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.AsyncChannelGateway;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelResponse;
import cn.tolim.righthand.domain.channel.ChannelTaskState;
import cn.tolim.righthand.domain.channel.GenerationArtifact;
import cn.tolim.righthand.plugin.ChannelModels;
import cn.tolim.righthand.plugin.PluginErrorCode;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

// Submits and polls provider-hosted video jobs; the provider owns execution time, the task owns the outcome.
public final class Cuckoo4jAsyncChannelGateway implements AsyncChannelGateway {

    private static final int DEFAULT_VIDEO_SECONDS = 5;
    private static final int MAX_VIDEO_SECONDS = 60;
    private static final String PROVIDER_TASK_ID = "providerTaskId";
    private static final String PROVIDER_STATUS = "providerStatus";
    private static final Pattern FAILURE_CODE = Pattern.compile("^[A-Z][A-Z0-9_]*$");
    private static final int MAX_FAILURE_CODE_LENGTH = 64;

    private final ProviderRegistry registry;

    public Cuckoo4jAsyncChannelGateway(ProviderRegistry registry) {
        this.registry = Validate.notNull(registry, "registry");
    }

    @Override
    public String submit(Channel channel, ChannelRequest request) {
        Validate.notNull(channel, "channel");
        Validate.notNull(request, "request");
        VideoProvider provider = videoProvider(channel);
        String modelId = ChannelModels.resolveModelId(ChannelCapability.VIDEO, channel, request);
        VideoGenerationRequest normalized = new VideoGenerationRequest(modelId, request.prompt(), "",
                Duration.ofSeconds(Cuckoo4jSupport.intOption(request, "durationSeconds", DEFAULT_VIDEO_SECONDS, 1,
                        MAX_VIDEO_SECONDS)),
                VideoFormat.widescreen1080p(false), List.of(), Map.of());
        try {
            return provider.submit(normalized).taskId();
        } catch (ProviderException exception) {
            throw new BizException(PluginErrorCode.PROVIDER_FAILED, exception, channel.name());
        }
    }

    @Override
    public ChannelTaskState poll(Channel channel, String providerTaskId) {
        Validate.notNull(channel, "channel");
        Validate.notBlank(providerTaskId, "providerTaskId");
        VideoProvider provider = videoProvider(channel);
        GenerationTask task;
        try {
            task = provider.fetch(providerTaskId);
        } catch (ProviderException exception) {
            ProviderFailure failure = exception.failure();
            return failure.category() == ProviderFailure.Category.CANCELED
                    ? ChannelTaskState.cancelled()
                    : ChannelTaskState.failed(failureCode(failure), failure.message());
        }
        return switch (task.status()) {
            case PENDING -> ChannelTaskState.pending();
            case RUNNING -> ChannelTaskState.running();
            case SUCCEEDED -> succeeded(task);
            case CANCELED -> ChannelTaskState.cancelled();
            case FAILED, EXPIRED -> ChannelTaskState.failed(
                    failureCode(task.failure().orElseGet(() -> ProviderFailure.of(
                            ProviderFailure.Category.UNKNOWN, task.status().name(), "Provider task " + task.taskId()
                                    + " ended as " + task.status()))),
                    failureMessage(task));
        };
    }

    @Override
    public void cancel(Channel channel, String providerTaskId) {
        // cuckoo4j 0.1 exposes no provider-side cancel; local cancellation still wins and the job is abandoned.
        throw new BizException(PluginErrorCode.ASYNC_CANCEL_UNSUPPORTED, providerTaskId);
    }

    private VideoProvider videoProvider(Channel channel) {
        MediaProvider provider = registry.findProvider(channel.name())
                .orElseThrow(() -> new BizException(PluginErrorCode.ASYNC_MEDIA_UNSUPPORTED, channel.name()));
        if (!(provider instanceof VideoProvider video)) {
            throw new BizException(PluginErrorCode.ASYNC_MEDIA_UNSUPPORTED, channel.name());
        }
        return video;
    }

    private static ChannelTaskState succeeded(GenerationTask task) {
        List<GenerationArtifact> artifacts = Cuckoo4jSupport.artifacts(task.artifacts());
        if (artifacts.isEmpty()) {
            return ChannelTaskState.failed("PROVIDER_ARTIFACTS_MISSING",
                    "Provider task " + task.taskId() + " succeeded without artifacts");
        }
        ChannelResponse response = new ChannelResponse(null, artifacts, List.of(), null,
                Cuckoo4jSupport.usage(task.usage()), Map.of(PROVIDER_TASK_ID, task.taskId(),
                PROVIDER_STATUS, task.status().name()));
        return ChannelTaskState.succeeded(response);
    }

    private static String failureMessage(GenerationTask task) {
        return task.failure()
                .map(ProviderFailure::message)
                .orElse("Provider task " + task.taskId() + " failed");
    }

    static String failureCode(ProviderFailure failure) {
        String raw = failure.code().isBlank() ? failure.category().name() : failure.code();
        String normalized = raw.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_]", "_")
                .replaceAll("^_+", "").replaceAll("_+$", "");
        if (normalized.length() > MAX_FAILURE_CODE_LENGTH) {
            normalized = normalized.substring(0, MAX_FAILURE_CODE_LENGTH);
        }
        if (normalized.isEmpty() || !Character.isLetter(normalized.charAt(0))) {
            normalized = failure.category().name() + "_" + normalized;
        }
        if (normalized.length() > MAX_FAILURE_CODE_LENGTH) {
            normalized = normalized.substring(0, MAX_FAILURE_CODE_LENGTH);
        }
        return FAILURE_CODE.matcher(normalized).matches() ? normalized : failure.category().name();
    }
}
