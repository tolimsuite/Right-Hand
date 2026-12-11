package cn.tolim.righthand.plugin.cuckoo4j;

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
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelGateway;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelResponse;
import cn.tolim.righthand.domain.channel.GenerationArtifact;
import cn.tolim.righthand.plugin.PluginErrorCode;

import java.util.List;

public final class Cuckoo4jChannelGateway implements ChannelGateway {

    private static final int DEFAULT_VIDEO_SECONDS = 5;
    private static final int MAX_VIDEO_SECONDS = 60;
    private static final int DEFAULT_IMAGE_COUNT = 1;
    private static final int MAX_IMAGE_COUNT = 10;

    private final Cuckoo4j cuckoo;

    public Cuckoo4jChannelGateway(Cuckoo4j cuckoo) {
        this.cuckoo = Validate.notNull(cuckoo, "cuckoo");
    }

    @Override
    public boolean supports(ChannelCapability capability) {
        return capability == ChannelCapability.IMAGE || capability == ChannelCapability.VIDEO;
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
        RequestContext context = RequestContext.of(Id.generate().value())
                .withAttribute(RequestContext.PREFERRED_PROVIDER, channel.name())
                .withAttribute(RequestContext.PREFERRED_MODEL, modelId);
        return switch (capability) {
            case IMAGE -> ImageIntent
                    .of(request.prompt(), imageFormat(request))
                    .withContext(context);
            case VIDEO -> VideoIntent
                    .of(request.prompt(), videoSeconds(request), VideoFormat.widescreen1080p(false))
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
}
