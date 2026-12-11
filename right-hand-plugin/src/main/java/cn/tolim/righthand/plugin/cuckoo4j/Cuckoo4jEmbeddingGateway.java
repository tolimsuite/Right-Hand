package cn.tolim.righthand.plugin.cuckoo4j;

import cn.tolim.cuckoo4j.contract.intent.MediaIntent;
import cn.tolim.cuckoo4j.contract.intent.RequestContext;
import cn.tolim.cuckoo4j.contract.intent.VectorIntent;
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
import cn.tolim.righthand.domain.channel.TextVector;
import cn.tolim.righthand.plugin.PluginErrorCode;

import java.util.List;

public final class Cuckoo4jEmbeddingGateway implements ChannelGateway {

    private static final int DEFAULT_DIMENSIONS = 1536;
    private static final int MIN_DIMENSIONS = 1;
    private static final int MAX_DIMENSIONS = 8192;

    private final Cuckoo4j cuckoo;

    public Cuckoo4jEmbeddingGateway(Cuckoo4j cuckoo) {
        this.cuckoo = Validate.notNull(cuckoo, "cuckoo");
    }

    @Override
    public boolean supports(ChannelCapability capability) {
        return capability == ChannelCapability.EMBEDDING;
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
        int dimensions = Cuckoo4jSupport.intOption(request, "dimensions", DEFAULT_DIMENSIONS,
                MIN_DIMENSIONS, MAX_DIMENSIONS);
        return new VectorIntent(context, Cuckoo4jSupport.texts(request), dimensions,
                Cuckoo4jSupport.metric(request), Cuckoo4jSupport.booleanOption(request, "query", false));
    }

    static ChannelResponse toResponse(PipelineResult result) {
        List<TextVector> vectors = Cuckoo4jSupport.textVectors(result.vectors());
        List<GenerationArtifact> artifacts = Cuckoo4jSupport.artifacts(result.artifacts());
        return new ChannelResponse(vectors.isEmpty() && artifacts.isEmpty() ? "" : null, artifacts, vectors,
                Cuckoo4jSupport.cost(result.cost()), Cuckoo4jSupport.usage(result.usage()),
                Cuckoo4jSupport.metadata(result));
    }
}
