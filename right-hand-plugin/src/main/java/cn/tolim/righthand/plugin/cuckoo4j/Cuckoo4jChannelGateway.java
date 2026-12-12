package cn.tolim.righthand.plugin.cuckoo4j;

import cn.tolim.cuckoo4j.contract.intent.AudioFormat;
import cn.tolim.cuckoo4j.contract.intent.AudioIntent;
import cn.tolim.cuckoo4j.contract.intent.ImageFormat;
import cn.tolim.cuckoo4j.contract.intent.ImageIntent;
import cn.tolim.cuckoo4j.contract.intent.MediaIntent;
import cn.tolim.cuckoo4j.contract.intent.RequestContext;
import cn.tolim.cuckoo4j.contract.intent.VideoFormat;
import cn.tolim.cuckoo4j.contract.intent.VideoIntent;
import cn.tolim.cuckoo4j.contract.pipeline.PipelineResult;
import cn.tolim.cuckoo4j.core.Cuckoo4j;
import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelGateway;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelResponse;
import cn.tolim.righthand.domain.channel.GenerationArtifact;
import cn.tolim.righthand.plugin.PluginErrorCode;

import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class Cuckoo4jChannelGateway implements ChannelGateway {

    private static final int DEFAULT_VIDEO_SECONDS = 5;
    private static final int MAX_VIDEO_SECONDS = 60;
    private static final int DEFAULT_IMAGE_COUNT = 1;
    private static final int MAX_IMAGE_COUNT = 10;
    private static final int AUDIO_CHARACTERS_PER_SECOND = 15;
    private static final int MAX_AUDIO_SECONDS = 300;
    private static final int DEFAULT_AUDIO_SAMPLE_RATE = 24000;
    private static final int MIN_AUDIO_SAMPLE_RATE = 8000;
    private static final int MAX_AUDIO_SAMPLE_RATE = 48000;
    private static final double DEFAULT_AUDIO_SPEED = 1.0;
    private static final double MIN_AUDIO_SPEED = 0.25;
    private static final double MAX_AUDIO_SPEED = 4.0;
    private static final String DEFAULT_AUDIO_CONTAINER = "mp3";
    private static final Set<String> AUDIO_CONTAINERS = Set.of("mp3", "wav", "opus", "aac", "flac");

    private final Cuckoo4j cuckoo;

    public Cuckoo4jChannelGateway(Cuckoo4j cuckoo) {
        this.cuckoo = Validate.notNull(cuckoo, "cuckoo");
    }

    @Override
    public boolean supports(ChannelCapability capability) {
        return capability == ChannelCapability.IMAGE || capability == ChannelCapability.VIDEO
                || capability == ChannelCapability.AUDIO;
    }

    @Override
    public ChannelResponse invoke(ChannelCapability capability, Channel channel, ChannelRequest request) {
        if (!supports(capability)) {
            throw new BizException(PluginErrorCode.NO_CAPABLE_MODEL, capability.code());
        }
        MediaIntent intent = toIntent(capability, channel, request);
        return toResponse(Cuckoo4jSupport.execute(cuckoo, intent, capability));
    }

    MediaIntent toIntent(ChannelCapability capability, Channel channel, ChannelRequest request) {
        Validate.notNull(channel, "channel");
        Validate.notNull(request, "request");
        String modelId = cn.tolim.righthand.plugin.ChannelModels.resolveModelId(capability, channel, request);
        RequestContext context = RequestContext.of(request.prompt())
                .withAttribute(RequestContext.PREFERRED_PROVIDER, channel.name())
                .withAttribute(RequestContext.PREFERRED_MODEL, modelId);
        return switch (capability) {
            case IMAGE -> ImageIntent
                    .of(request.prompt(), imageFormat(request))
                    .withContext(context);
            case VIDEO -> VideoIntent
                    .of(request.prompt(), videoSeconds(request), VideoFormat.widescreen1080p(false))
                    .withContext(context);
            case AUDIO -> AudioIntent
                    .of(request.prompt(), audioSeconds(request), audioFormat(request))
                    .withContext(context);
            default -> throw new BizException(PluginErrorCode.NO_CAPABLE_MODEL, capability.code());
        };
    }

    static ChannelResponse toResponse(PipelineResult result) {
        List<GenerationArtifact> artifacts = Cuckoo4jSupport.artifacts(result.artifacts());
        return new ChannelResponse(artifacts.isEmpty() ? "" : null, artifacts, List.of(),
                Cuckoo4jSupport.cost(result.cost()), Cuckoo4jSupport.usage(result.usage()),
                Cuckoo4jSupport.metadata(result));
    }

    private static ImageFormat imageFormat(ChannelRequest request) {
        return ImageFormat.square1024(
                Cuckoo4jSupport.intOption(request, "count", DEFAULT_IMAGE_COUNT, 1, MAX_IMAGE_COUNT));
    }

    private static int videoSeconds(ChannelRequest request) {
        return Cuckoo4jSupport.intOption(request, "durationSeconds", DEFAULT_VIDEO_SECONDS, 1,
                MAX_VIDEO_SECONDS);
    }

    private static int audioSeconds(ChannelRequest request) {
        int estimated = Math.clamp(Math.ceilDiv(request.prompt().length(), AUDIO_CHARACTERS_PER_SECOND), 1,
                MAX_AUDIO_SECONDS);
        return Cuckoo4jSupport.intOption(request, "durationSeconds", estimated, 1, MAX_AUDIO_SECONDS);
    }

    private static AudioFormat audioFormat(ChannelRequest request) {
        return new AudioFormat(audioContainer(request),
                Cuckoo4jSupport.intOption(request, "sampleRate", DEFAULT_AUDIO_SAMPLE_RATE,
                        MIN_AUDIO_SAMPLE_RATE, MAX_AUDIO_SAMPLE_RATE),
                1,
                Cuckoo4jSupport.stringOption(request, "voice"),
                "",
                Cuckoo4jSupport.doubleOption(request, "speed", DEFAULT_AUDIO_SPEED, MIN_AUDIO_SPEED,
                        MAX_AUDIO_SPEED));
    }

    private static String audioContainer(ChannelRequest request) {
        Object raw = request.options().get("format");
        String container = raw == null ? DEFAULT_AUDIO_CONTAINER : raw.toString().strip().toLowerCase(Locale.ROOT);
        if (!AUDIO_CONTAINERS.contains(container)) {
            throw new BizException(PluginErrorCode.INVALID_OPTION, "format");
        }
        return container;
    }
}
