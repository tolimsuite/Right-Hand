package cn.tolim.righthand.plugin.cuckoo4j;

import cn.tolim.cuckoo4j.contract.Modality;
import cn.tolim.cuckoo4j.contract.capability.AspectRatio;
import cn.tolim.cuckoo4j.contract.capability.CostProfile;
import cn.tolim.cuckoo4j.contract.capability.DurationRange;
import cn.tolim.cuckoo4j.contract.capability.ImageCapability;
import cn.tolim.cuckoo4j.contract.capability.ModelCapabilities;
import cn.tolim.cuckoo4j.contract.capability.Resolution;
import cn.tolim.cuckoo4j.contract.capability.VideoCapability;
import cn.tolim.cuckoo4j.contract.error.ProviderException;
import cn.tolim.cuckoo4j.contract.generation.GenerationTask;
import cn.tolim.cuckoo4j.contract.generation.GenerationUsage;
import cn.tolim.cuckoo4j.contract.generation.MediaArtifact;
import cn.tolim.cuckoo4j.contract.generation.ProviderFailure;
import cn.tolim.cuckoo4j.contract.generation.VideoGenerationRequest;
import cn.tolim.cuckoo4j.contract.provider.MediaProvider;
import cn.tolim.cuckoo4j.contract.provider.VideoProvider;
import cn.tolim.cuckoo4j.core.registry.DefaultProviderRegistry;
import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelModel;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.domain.channel.ChannelResponse;
import cn.tolim.righthand.domain.channel.ChannelTaskState;
import cn.tolim.righthand.domain.channel.GenerationArtifact;
import cn.tolim.righthand.plugin.PluginErrorCode;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Cuckoo4jAsyncChannelGatewayTest {

    private static final String PROVIDER = "demo";
    private static final Channel VIDEO_CHANNEL = new Channel(Id.generate(), PROVIDER, true,
            List.of(new ChannelModel("video-15", ChannelCapability.VIDEO)));
    private static final Channel IMAGE_ONLY_CHANNEL = new Channel(Id.generate(), "imagehub", true,
            List.of(new ChannelModel("image-1", ChannelCapability.IMAGE)));

    private final FakeVideoProvider provider = new FakeVideoProvider();
    private final Cuckoo4jAsyncChannelGateway gateway = new Cuckoo4jAsyncChannelGateway(
            new DefaultProviderRegistry(List.of(provider, imageOnlyProvider())));

    @Test
    void submitsTheVideoJobWithTheResolvedModelAndDuration() {
        provider.submitTask = GenerationTask.pending("job-1", PROVIDER, "video-15", Modality.VIDEO);

        String taskId = gateway.submit(VIDEO_CHANNEL,
                new ChannelRequest(null, "a wave", Map.of("durationSeconds", 8)));

        assertEquals("job-1", taskId);
        assertEquals("video-15", provider.lastSubmit.get().modelId());
        assertEquals("a wave", provider.lastSubmit.get().prompt());
        assertEquals(Duration.ofSeconds(8), provider.lastSubmit.get().duration());
    }

    @Test
    void mapsPendingAndRunningProviderStates() {
        provider.fetchTask = GenerationTask.pending("job-1", PROVIDER, "video-15", Modality.VIDEO);
        assertEquals(ChannelTaskState.Status.PENDING, gateway.poll(VIDEO_CHANNEL, "job-1").status());

        provider.fetchTask = runningTask();
        assertEquals(ChannelTaskState.Status.RUNNING, gateway.poll(VIDEO_CHANNEL, "job-1").status());
    }

    @Test
    void mapsASucceededProviderTaskToArtifacts() {
        provider.fetchTask = GenerationTask.succeeded("job-1", PROVIDER, "video-15", Modality.VIDEO,
                List.of(MediaArtifact.video(URI.create("file:///tmp/out.mp4"), Duration.ofSeconds(5),
                        Resolution.FHD_1080, 2048L)),
                GenerationUsage.video(Duration.ofSeconds(5)), Map.of());

        ChannelTaskState state = gateway.poll(VIDEO_CHANNEL, "job-1");

        assertEquals(ChannelTaskState.Status.SUCCEEDED, state.status());
        ChannelResponse response = state.result();
        assertEquals(1, response.artifacts().size());
        GenerationArtifact artifact = response.artifacts().getFirst();
        assertEquals("file:///tmp/out.mp4", artifact.uri());
        assertEquals("video/mp4", artifact.mediaType());
        assertEquals(2048L, artifact.metadata().get("sizeBytes"));
        assertEquals("job-1", response.metadata().get("providerTaskId"));
    }

    @Test
    void failsAProviderTaskThatSucceededWithoutArtifacts() {
        provider.fetchTask = GenerationTask.succeeded("job-1", PROVIDER, "video-15", Modality.VIDEO,
                List.of(), GenerationUsage.empty(), Map.of());

        ChannelTaskState state = gateway.poll(VIDEO_CHANNEL, "job-1");

        assertEquals(ChannelTaskState.Status.FAILED, state.status());
        assertEquals("PROVIDER_ARTIFACTS_MISSING", state.failureCode());
    }

    @Test
    void mapsAProviderFailureToAStableFailureCode() {
        provider.fetchFailure = new ProviderException(ProviderFailure.of(ProviderFailure.Category.SERVER_ERROR,
                "server error!", "Provider exploded"));

        ChannelTaskState state = gateway.poll(VIDEO_CHANNEL, "job-1");

        assertEquals(ChannelTaskState.Status.FAILED, state.status());
        assertEquals("SERVER_ERROR", state.failureCode());
        assertEquals("Provider exploded", state.failureMessage());
    }

    @Test
    void mapsACanceledProviderFailureToCancelled() {
        provider.fetchFailure = new ProviderException(ProviderFailure.of(ProviderFailure.Category.CANCELED,
                "canceled", "Provider cancelled"));

        assertEquals(ChannelTaskState.Status.CANCELLED, gateway.poll(VIDEO_CHANNEL, "job-1").status());
    }

    @Test
    void mapsAFailedProviderTaskWithItsOwnFailureCode() {
        provider.fetchTask = GenerationTask.failed("job-1", PROVIDER, "video-15", Modality.VIDEO,
                ProviderFailure.of(ProviderFailure.Category.CONTENT_POLICY, "policy_blocked", "Blocked"));

        ChannelTaskState state = gateway.poll(VIDEO_CHANNEL, "job-1");

        assertEquals(ChannelTaskState.Status.FAILED, state.status());
        assertEquals("POLICY_BLOCKED", state.failureCode());
    }

    @Test
    void rejectsChannelsWithoutAnAsynchronousVideoProvider() {
        BizException unsupported = assertThrows(BizException.class,
                () -> gateway.submit(IMAGE_ONLY_CHANNEL, ChannelRequest.of("a wave")));
        assertEquals(PluginErrorCode.ASYNC_MEDIA_UNSUPPORTED, unsupported.errorCode());

        BizException unknown = assertThrows(BizException.class, () -> gateway.poll(
                new Channel(Id.generate(), "absent", true, List.of(
                        new ChannelModel("video-15", ChannelCapability.VIDEO))), "job-1"));
        assertEquals(PluginErrorCode.ASYNC_MEDIA_UNSUPPORTED, unknown.errorCode());
    }

    @Test
    void wrapsAProviderSubmissionFailureAsAProviderError() {
        provider.submitFailure = new ProviderException(ProviderFailure.of(ProviderFailure.Category.RATE_LIMIT,
                "rate_limited", "Slow down"));

        BizException failure = assertThrows(BizException.class,
                () -> gateway.submit(VIDEO_CHANNEL, ChannelRequest.of("a wave")));

        assertEquals(PluginErrorCode.PROVIDER_FAILED, failure.errorCode());
    }

    @Test
    void refusesProviderSideCancellation() {
        BizException failure = assertThrows(BizException.class, () -> gateway.cancel(VIDEO_CHANNEL, "job-1"));

        assertEquals(PluginErrorCode.ASYNC_CANCEL_UNSUPPORTED, failure.errorCode());
    }

    @Test
    void normalizesProviderFailureCodes() {
        assertEquals("RATE_LIMIT",
                Cuckoo4jAsyncChannelGateway.failureCode(ProviderFailure.of(ProviderFailure.Category.RATE_LIMIT,
                        "rate limit!", "Slow down")));
        assertEquals("TIMEOUT",
                Cuckoo4jAsyncChannelGateway.failureCode(ProviderFailure.timeout("too slow")));
        assertEquals("UNKNOWN_500", Cuckoo4jAsyncChannelGateway.failureCode(
                ProviderFailure.of(ProviderFailure.Category.UNKNOWN, "500", "mystery")));
        assertEquals("UNKNOWN_10", Cuckoo4jAsyncChannelGateway.failureCode(
                ProviderFailure.of(ProviderFailure.Category.UNKNOWN, "unknown-10", "mystery")));
        assertTrue(Cuckoo4jAsyncChannelGateway.failureCode(ProviderFailure.of(ProviderFailure.Category.UNKNOWN,
                "x".repeat(200), "mystery")).length() <= 64);
    }

    private static GenerationTask runningTask() {
        return new GenerationTask("job-1", PROVIDER, "video-15", Modality.VIDEO, GenerationTask.Status.RUNNING,
                List.of(), GenerationUsage.empty(), null, null, null, Map.of());
    }

    private static MediaProvider imageOnlyProvider() {
        ModelCapabilities model = ModelCapabilities.of("imagehub", "image-1", "image-1",
                List.of(ImageCapability.standard(Set.of(AspectRatio.SQUARE), Resolution.HD_720, 4, 0,
                        Set.of(ImageCapability.Feature.TEXT_TO_IMAGE))),
                CostProfile.free("USD"), Map.of());
        return new MediaProvider() {
            @Override
            public String providerId() {
                return "imagehub";
            }

            @Override
            public String displayName() {
                return "Image hub";
            }

            @Override
            public List<ModelCapabilities> capabilities() {
                return List.of(model);
            }
        };
    }

    private static final class FakeVideoProvider implements VideoProvider {

        private final AtomicReference<VideoGenerationRequest> lastSubmit = new AtomicReference<>();
        private GenerationTask submitTask;
        private GenerationTask fetchTask;
        private ProviderException submitFailure;
        private ProviderException fetchFailure;

        @Override
        public String providerId() {
            return PROVIDER;
        }

        @Override
        public String displayName() {
            return "Demo";
        }

        @Override
        public List<ModelCapabilities> capabilities() {
            ModelCapabilities model = ModelCapabilities.video(PROVIDER, "video-15",
                    VideoCapability.standard(DurationRange.ofSeconds(4, 15),
                            Set.of(AspectRatio.WIDESCREEN_16_9), Set.of(Resolution.FHD_1080),
                            Set.of(VideoCapability.Feature.TEXT_TO_VIDEO), 2, 0, Duration.ofSeconds(5)),
                    CostProfile.free("USD"));
            return List.of(model);
        }

        @Override
        public GenerationTask submit(VideoGenerationRequest request) {
            if (submitFailure != null) {
                throw submitFailure;
            }
            lastSubmit.set(request);
            return submitTask;
        }

        @Override
        public GenerationTask fetch(String taskId) {
            if (fetchFailure != null) {
                throw fetchFailure;
            }
            return fetchTask;
        }
    }
}
