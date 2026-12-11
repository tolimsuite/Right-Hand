package cn.tolim.righthand.plugin.cuckoo4j;

import cn.tolim.cuckoo4j.contract.capability.CostProfile;
import cn.tolim.cuckoo4j.contract.capability.CostUnit;
import cn.tolim.cuckoo4j.contract.capability.DistanceMetric;
import cn.tolim.cuckoo4j.contract.capability.ImageCapability;
import cn.tolim.cuckoo4j.contract.capability.ModelCapabilities;
import cn.tolim.cuckoo4j.contract.capability.Resolution;
import cn.tolim.cuckoo4j.contract.capability.AspectRatio;
import cn.tolim.cuckoo4j.contract.capability.VectorCapability;
import cn.tolim.cuckoo4j.contract.error.NoCapableModelException;
import cn.tolim.cuckoo4j.contract.generation.EmbeddingVector;
import cn.tolim.cuckoo4j.contract.generation.GenerationUsage;
import cn.tolim.cuckoo4j.contract.intent.RequestContext;
import cn.tolim.cuckoo4j.contract.intent.VectorIntent;
import cn.tolim.cuckoo4j.contract.pipeline.PipelineResult;
import cn.tolim.cuckoo4j.contract.plan.GenerationPlan;
import cn.tolim.cuckoo4j.contract.provider.MediaProvider;
import cn.tolim.cuckoo4j.core.Cuckoo4j;
import cn.tolim.cuckoo4j.core.planning.DefaultPlanningEngine;
import cn.tolim.cuckoo4j.core.registry.DefaultProviderRegistry;
import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelModel;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelResponse;
import cn.tolim.righthand.plugin.PluginErrorCode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Cuckoo4jEmbeddingGatewayTest {

    private static final Channel CHANNEL = new Channel(Id.generate(), "demo", true, List.of(
            new ChannelModel("embed-1", ChannelCapability.EMBEDDING),
            new ChannelModel("image-1", ChannelCapability.IMAGE)));

    private static VectorCapability vectorCapability() {
        return VectorCapability.standard(Set.of(1536), Set.of(DistanceMetric.COSINE), 16, 8192,
                Set.of(VectorCapability.Feature.TEXT));
    }

    private static MediaProvider embeddingProvider() {
        ModelCapabilities model = ModelCapabilities.vector("demo", "embed-1", vectorCapability(),
                CostProfile.of("USD", Map.of(CostUnit.REQUEST, new BigDecimal("0.0001"))));
        return new MediaProvider() {
            @Override
            public String providerId() {
                return "demo";
            }

            @Override
            public String displayName() {
                return "Demo";
            }

            @Override
            public List<ModelCapabilities> capabilities() {
                return List.of(model);
            }
        };
    }

    private static Cuckoo4jEmbeddingGateway gateway() {
        return new Cuckoo4jEmbeddingGateway(Cuckoo4j.builder().provider(embeddingProvider()).build());
    }

    @Test
    void supportsEmbeddingOnly() {
        Cuckoo4jEmbeddingGateway gateway = gateway();
        assertTrue(gateway.supports(ChannelCapability.EMBEDDING));
        assertFalse(gateway.supports(ChannelCapability.IMAGE));
        assertEquals(PluginErrorCode.NO_CAPABLE_MODEL,
                assertThrows(BizException.class,
                        () -> gateway.invoke(ChannelCapability.IMAGE, CHANNEL, ChannelRequest.of("hi"))).errorCode());
    }

    @Test
    void mapsVectorIntentWithDefaultsAndOptions() {
        VectorIntent defaults = (VectorIntent) gateway().toIntent(ChannelCapability.EMBEDDING, CHANNEL,
                ChannelRequest.of("hello"));
        assertEquals(List.of("hello"), defaults.texts());
        assertEquals(1536, defaults.dimensions());
        assertEquals(DistanceMetric.COSINE, defaults.metric());
        assertFalse(defaults.query());
        assertEquals("demo", defaults.context().attribute(RequestContext.PREFERRED_PROVIDER, null));
        assertEquals("embed-1", defaults.context().attribute(RequestContext.PREFERRED_MODEL, null));

        VectorIntent configured = (VectorIntent) gateway().toIntent(ChannelCapability.EMBEDDING, CHANNEL,
                new ChannelRequest(null, "ignored", Map.of(
                        "texts", List.of("a", "b"),
                        "dimensions", 768,
                        "metric", "euclidean",
                        "query", true)));
        assertEquals(List.of("a", "b"), configured.texts());
        assertEquals(768, configured.dimensions());
        assertEquals(DistanceMetric.EUCLIDEAN, configured.metric());
        assertTrue(configured.query());
    }

    @Test
    void rejectsInvalidOptionsAndUnknownModels() {
        assertEquals(PluginErrorCode.INVALID_OPTION,
                assertThrows(BizException.class, () -> gateway().toIntent(ChannelCapability.EMBEDDING, CHANNEL,
                        new ChannelRequest(null, "p", Map.of("texts", List.of())))).errorCode());
        assertThrows(BizException.class, () -> gateway().toIntent(ChannelCapability.EMBEDDING, CHANNEL,
                new ChannelRequest(null, "p", Map.of("texts", List.of("ok", " ")))));
        assertThrows(BizException.class, () -> gateway().toIntent(ChannelCapability.EMBEDDING, CHANNEL,
                new ChannelRequest(null, "p", Map.of("dimensions", 0))));
        assertThrows(BizException.class, () -> gateway().toIntent(ChannelCapability.EMBEDDING, CHANNEL,
                new ChannelRequest(null, "p", Map.of("metric", "unknown"))));
        assertThrows(BizException.class, () -> gateway().toIntent(ChannelCapability.EMBEDDING, CHANNEL,
                new ChannelRequest(null, "p", Map.of("query", "maybe"))));
        assertThrows(BizException.class, () -> gateway().toIntent(ChannelCapability.EMBEDDING, CHANNEL,
                ChannelRequest.of("missing", "p")));
    }

    @Test
    void translatesNoCapableModelFromCuckoo4j() {
        ModelCapabilities imageModel = ModelCapabilities.image("image-only", "image-1",
                ImageCapability.standard(Set.of(AspectRatio.SQUARE), Resolution.HD_720, 1, 0,
                        Set.of(ImageCapability.Feature.TEXT_TO_IMAGE)),
                CostProfile.free("USD"));
        MediaProvider imageOnlyProvider = new MediaProvider() {
            @Override
            public String providerId() {
                return "image-only";
            }

            @Override
            public String displayName() {
                return "Image Only";
            }

            @Override
            public List<ModelCapabilities> capabilities() {
                return List.of(imageModel);
            }
        };
        Cuckoo4jEmbeddingGateway gateway =
                new Cuckoo4jEmbeddingGateway(Cuckoo4j.builder().provider(imageOnlyProvider).build());
        BizException exception = assertThrows(BizException.class,
                () -> gateway.invoke(ChannelCapability.EMBEDDING, CHANNEL, ChannelRequest.of("prompt")));
        assertEquals(PluginErrorCode.NO_CAPABLE_MODEL, exception.errorCode());
        assertTrue(exception.getCause() instanceof NoCapableModelException);
    }

    @Test
    void mapsPipelineVectorsBackToDomainResponse() {
        DefaultProviderRegistry registry = new DefaultProviderRegistry();
        registry.register(embeddingProvider());
        DefaultPlanningEngine planner = new DefaultPlanningEngine(registry);
        VectorIntent intent = (VectorIntent) gateway().toIntent(ChannelCapability.EMBEDDING, CHANNEL,
                ChannelRequest.of("hello"));
        GenerationPlan plan = planner.plan(intent);

        float[] values = new float[1536];
        values[0] = 0.5f;
        PipelineResult result = new PipelineResult(plan, List.of(),
                List.of(new EmbeddingVector("hello", values)),
                GenerationUsage.embedding(7), List.of("task-9"));

        ChannelResponse response = Cuckoo4jEmbeddingGateway.toResponse(result);
        assertNotNull(response);
        assertEquals(1, response.vectors().size());
        assertEquals("hello", response.vectors().getFirst().text());
        assertEquals(1536, response.vectors().getFirst().values().size());
        assertEquals("USD", response.cost().baseline().currency().getCurrencyCode());
        assertEquals(7, response.usage().inputTokens().value() + response.usage().outputTokens().value());
        assertTrue(response.artifacts().isEmpty());
    }
}
