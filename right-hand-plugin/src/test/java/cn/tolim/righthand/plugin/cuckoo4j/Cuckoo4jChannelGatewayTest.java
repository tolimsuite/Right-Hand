package cn.tolim.righthand.plugin.cuckoo4j;

import cn.tolim.cuckoo4j.contract.Modality;
import cn.tolim.cuckoo4j.contract.capability.AspectRatio;
import cn.tolim.cuckoo4j.contract.capability.CostProfile;
import cn.tolim.cuckoo4j.contract.capability.CostUnit;
import cn.tolim.cuckoo4j.contract.capability.DurationRange;
import cn.tolim.cuckoo4j.contract.capability.ImageCapability;
import cn.tolim.cuckoo4j.contract.capability.ModelCapabilities;
import cn.tolim.cuckoo4j.contract.capability.Resolution;
import cn.tolim.cuckoo4j.contract.capability.VideoCapability;
import cn.tolim.cuckoo4j.contract.error.NoCapableModelException;
import cn.tolim.cuckoo4j.contract.generation.GenerationUsage;
import cn.tolim.cuckoo4j.contract.generation.MediaArtifact;
import cn.tolim.cuckoo4j.contract.intent.AudioIntent;
import cn.tolim.cuckoo4j.contract.intent.ImageIntent;
import cn.tolim.cuckoo4j.contract.intent.RequestContext;
import cn.tolim.cuckoo4j.contract.intent.VideoIntent;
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
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Cuckoo4jChannelGatewayTest {

    private static final Channel CHANNEL = new Channel(Id.generate(), "demo", true, List.of(
            new ChannelModel("video-15", ChannelCapability.VIDEO),
            new ChannelModel("tts-1", ChannelCapability.AUDIO),
            new ChannelModel("image-1", ChannelCapability.IMAGE)));

    private static VideoCapability videoCapability() {
        return VideoCapability.standard(
                DurationRange.ofSeconds(4, 15),
                Set.of(AspectRatio.WIDESCREEN_16_9),
                Set.of(Resolution.HD_720, Resolution.FHD_1080),
                Set.of(VideoCapability.Feature.TEXT_TO_VIDEO, VideoCapability.Feature.NATIVE_AUDIO),
                2, 1, Duration.ofSeconds(5));
    }

    private static MediaProvider provider() {
        ModelCapabilities model = ModelCapabilities.video("demo", "video-15", videoCapability(),
                CostProfile.of("USD", Map.of(CostUnit.GENERATED_SECOND, new BigDecimal("0.10"))));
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

    private static Cuckoo4jChannelGateway gateway() {
        return new Cuckoo4jChannelGateway(Cuckoo4j.builder().provider(provider()).build());
    }

    @Test
    void supportsImageVideoAndAudioOnly() {
        Cuckoo4jChannelGateway gateway = gateway();
        assertTrue(gateway.supports(ChannelCapability.IMAGE));
        assertTrue(gateway.supports(ChannelCapability.VIDEO));
        assertTrue(gateway.supports(ChannelCapability.AUDIO));
        assertFalse(gateway.supports(ChannelCapability.EMBEDDING));
        assertFalse(gateway.supports(ChannelCapability.LLM));
        assertEquals(PluginErrorCode.NO_CAPABLE_MODEL,
                assertThrows(BizException.class,
                        () -> gateway.invoke(ChannelCapability.LLM, CHANNEL, ChannelRequest.of("hi"))).errorCode());
    }

    @Test
    void mapsVideoIntentWithOptionsAndPreferredModel() {
        VideoIntent intent = (VideoIntent) gateway().toIntent(ChannelCapability.VIDEO, CHANNEL,
                new ChannelRequest(null, "rain city", Map.of("durationSeconds", 12)));
        assertEquals(Duration.ofSeconds(12), intent.targetDuration());
        assertEquals("demo", intent.context().attribute(RequestContext.PREFERRED_PROVIDER, null));
        assertEquals("video-15", intent.context().attribute(RequestContext.PREFERRED_MODEL, null));
    }

    @Test
    void mapsImageIntentWithCountOption() {
        ImageIntent single = (ImageIntent) gateway().toIntent(ChannelCapability.IMAGE, CHANNEL,
                ChannelRequest.of("logo"));
        assertEquals(1, single.format().count());
        ImageIntent triple = (ImageIntent) gateway().toIntent(ChannelCapability.IMAGE, CHANNEL,
                new ChannelRequest(null, "logo", Map.of("count", "3")));
        assertEquals(3, triple.format().count());
    }

    @Test
    void mapsAudioIntentWithVoiceOptionsAndEstimatedDuration() {
        AudioIntent intent = (AudioIntent) gateway().toIntent(ChannelCapability.AUDIO, CHANNEL,
                new ChannelRequest(null, "hello world", Map.of("voice", "alloy")));
        assertEquals(Duration.ofSeconds(1), intent.targetDuration());
        assertEquals("alloy", intent.format().voiceId());
        assertEquals("mp3", intent.format().container());
        assertEquals(24000, intent.format().sampleRate());
        assertEquals(1.0, intent.format().speed());
        assertEquals("tts-1", intent.context().attribute(RequestContext.PREFERRED_MODEL, null));

        AudioIntent tuned = (AudioIntent) gateway().toIntent(ChannelCapability.AUDIO, CHANNEL,
                new ChannelRequest("tts-1", "x".repeat(60), Map.of("voice", "nova", "format", "wav",
                        "sampleRate", "44100", "speed", 1.5, "durationSeconds", 12)));
        assertEquals(Duration.ofSeconds(12), tuned.targetDuration());
        assertEquals("wav", tuned.format().container());
        assertEquals(44100, tuned.format().sampleRate());
        assertEquals(1.5, tuned.format().speed());

        AudioIntent clamped = (AudioIntent) gateway().toIntent(ChannelCapability.AUDIO, CHANNEL,
                new ChannelRequest(null, "x".repeat(5000), Map.of("voice", "alloy")));
        assertEquals(Duration.ofSeconds(300), clamped.targetDuration());
    }

    @Test
    void rejectsAudioRequestsWithoutVoiceOrWithInvalidOptions() {
        assertEquals(PluginErrorCode.INVALID_OPTION, assertThrows(BizException.class,
                () -> gateway().toIntent(ChannelCapability.AUDIO, CHANNEL,
                        new ChannelRequest(null, "hello", Map.of()))).errorCode());
        assertEquals(PluginErrorCode.INVALID_OPTION, assertThrows(BizException.class,
                () -> gateway().toIntent(ChannelCapability.AUDIO, CHANNEL,
                        new ChannelRequest(null, "hello", Map.of("voice", "alloy", "format", "midi")))).errorCode());
        assertEquals(PluginErrorCode.INVALID_OPTION, assertThrows(BizException.class,
                () -> gateway().toIntent(ChannelCapability.AUDIO, CHANNEL,
                        new ChannelRequest(null, "hello", Map.of("voice", "alloy", "sampleRate", "1")))).errorCode());
        assertEquals(PluginErrorCode.INVALID_OPTION, assertThrows(BizException.class,
                () -> gateway().toIntent(ChannelCapability.AUDIO, CHANNEL,
                        new ChannelRequest(null, "hello", Map.of("voice", "alloy", "speed", "9")))).errorCode());
        assertEquals(PluginErrorCode.INVALID_OPTION, assertThrows(BizException.class,
                () -> gateway().toIntent(ChannelCapability.AUDIO, CHANNEL,
                        new ChannelRequest(null, "hello", Map.of("voice", "alloy", "speed", "NaN")))).errorCode());
        assertEquals(PluginErrorCode.INVALID_OPTION, assertThrows(BizException.class,
                () -> gateway().toIntent(ChannelCapability.AUDIO, CHANNEL,
                        new ChannelRequest(null, "hello", Map.of("voice", "alloy", "speed", "fast")))).errorCode());
        Channel imageOnly = new Channel(Id.generate(), "demo", true,
                List.of(new ChannelModel("image-1", ChannelCapability.IMAGE)));
        assertEquals(PluginErrorCode.MODEL_NOT_FOUND, assertThrows(BizException.class,
                () -> gateway().toIntent(ChannelCapability.AUDIO, imageOnly,
                        new ChannelRequest(null, "hello", Map.of("voice", "alloy")))).errorCode());
    }

    @Test
    void rejectsInvalidOptionsAndUnknownModels() {
        assertEquals(PluginErrorCode.INVALID_OPTION,
                assertThrows(BizException.class,
                        () -> gateway().toIntent(ChannelCapability.VIDEO, CHANNEL,
                                new ChannelRequest(null, "p", Map.of("durationSeconds", "abc")))).errorCode());
        assertThrows(BizException.class,
                () -> gateway().toIntent(ChannelCapability.VIDEO, CHANNEL,
                        new ChannelRequest(null, "p", Map.of("durationSeconds", 0))));
        assertThrows(BizException.class,
                () -> gateway().toIntent(ChannelCapability.IMAGE, CHANNEL,
                        new ChannelRequest("missing", "p", Map.of())));
        assertThrows(BizException.class,
                () -> gateway().toIntent(ChannelCapability.IMAGE, CHANNEL,
                        ChannelRequest.of("video-15", "p")));
        Channel imageOnly = new Channel(Id.generate(), "demo", true,
                List.of(new ChannelModel("image-1", ChannelCapability.IMAGE)));
        assertThrows(BizException.class,
                () -> gateway().toIntent(ChannelCapability.VIDEO, imageOnly, ChannelRequest.of("p")));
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
        Cuckoo4jChannelGateway gateway =
                new Cuckoo4jChannelGateway(Cuckoo4j.builder().provider(imageOnlyProvider).build());
        BizException exception = assertThrows(BizException.class,
                () -> gateway.invoke(ChannelCapability.VIDEO, CHANNEL, ChannelRequest.of("prompt")));
        assertEquals(PluginErrorCode.NO_CAPABLE_MODEL, exception.errorCode());
        assertTrue(exception.getCause() instanceof NoCapableModelException);
    }

    @Test
    void mapsPipelineResultBackToDomainResponse() {
        DefaultProviderRegistry registry = new DefaultProviderRegistry();
        registry.register(provider());
        DefaultPlanningEngine planner = new DefaultPlanningEngine(registry);
        VideoIntent intent = (VideoIntent) gateway().toIntent(ChannelCapability.VIDEO, CHANNEL,
                ChannelRequest.of("rain city"));
        GenerationPlan plan = planner.plan(intent);
        MediaArtifact artifact = MediaArtifact.video(URI.create("file:///tmp/fake.mp4"),
                Duration.ofSeconds(5), Resolution.FHD_1080, 1024L);
        PipelineResult result = new PipelineResult(plan, List.of(artifact), List.of(),
                GenerationUsage.video(Duration.ofSeconds(5)), List.of("task-1"));

        ChannelResponse response = Cuckoo4jChannelGateway.toResponse(result);
        assertEquals(1, response.artifacts().size());
        assertTrue(response.artifacts().getFirst().uri().contains("fake.mp4"));
        assertEquals("video/mp4", response.artifacts().getFirst().mediaType());
        assertEquals("USD", response.cost().baseline().currency().getCurrencyCode());
        assertNotNull(response.metadata().get("providerTaskIds"));
        assertNotNull(response.usage());
        assertEquals(Modality.VIDEO.name(), response.artifacts().getFirst().metadata().get("modality"));
    }
}
