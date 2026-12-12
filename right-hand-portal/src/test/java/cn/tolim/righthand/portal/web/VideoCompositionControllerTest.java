package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.media.VideoCompositionOperation;
import cn.tolim.righthand.domain.media.VideoSubtitles;
import cn.tolim.righthand.plugin.PluginErrorCode;
import cn.tolim.righthand.plugin.video.VideoCompositionService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class VideoCompositionControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final String SHA256 = "a".repeat(64);
    private static final Id TASK_ID = Id.of("11111111-1111-1111-1111-111111111111");
    private static final Id CANVAS_ID = Id.of("22222222-2222-2222-2222-222222222222");
    private static final Id FIRST_ASSET = Id.of("33333333-3333-3333-3333-333333333333");
    private static final Id SECOND_ASSET = Id.of("44444444-4444-4444-4444-444444444444");

    private final VideoCompositionService service = mock(VideoCompositionService.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new VideoCompositionController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void concatReturns201WithTheComposedAssetAndItsContentLocation() throws Exception {
        MediaAsset composed = composed("video/mp4", null, null);
        when(service.compose(any())).thenReturn(composed);

        MvcResult result = mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"concat","assetIds":["%s","%s"]}
                                """.formatted(FIRST_ASSET.value(), SECOND_ASSET.value())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assetId").value(composed.assetId().value()))
                .andExpect(jsonPath("$.uri").value("memory://assets/composed"))
                .andExpect(jsonPath("$.mediaType").value("video/mp4"))
                .andExpect(jsonPath("$.sizeBytes").value(2048))
                .andExpect(jsonPath("$.sha256").value(SHA256))
                .andExpect(jsonPath("$.createdAt").value(NOW.toString()))
                .andReturn();

        assertEquals("/apis/right-hand.tolim.cn/v1/assets/" + composed.assetId().value() + "/content",
                result.getResponse().getHeader(HttpHeaders.LOCATION));
        VideoCompositionOperation.Concat concat = assertInstanceOf(VideoCompositionOperation.Concat.class,
                capturedOperation());
        assertEquals(List.of(FIRST_ASSET.value(), SECOND_ASSET.value()),
                concat.assetIds().stream().map(Id::value).toList());
    }

    @Test
    void trimCarriesTheRequestedWindow() throws Exception {
        MediaAsset composed = composed("video/mp4", null, null);
        when(service.compose(any())).thenReturn(composed);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"trim","assetIds":["%s"],"startSeconds":0.25,"endSeconds":1.75}
                                """.formatted(FIRST_ASSET.value())))
                .andExpect(status().isCreated());

        VideoCompositionOperation.Trim trim = assertInstanceOf(VideoCompositionOperation.Trim.class,
                capturedOperation());
        assertEquals(FIRST_ASSET, trim.assetId());
        assertEquals(0.25, trim.startSeconds());
        assertEquals(1.75, trim.endSeconds());
    }

    @Test
    void frameCarriesTheRequestedTimestampAndReturnsThePngMetadata() throws Exception {
        MediaAsset frame = composed("image/png", 64, 64);
        when(service.compose(any())).thenReturn(frame);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"frame","assetIds":["%s"],"frameAtSeconds":0.5}
                                """.formatted(FIRST_ASSET.value())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mediaType").value("image/png"))
                .andExpect(jsonPath("$.width").value(64))
                .andExpect(jsonPath("$.height").value(64));

        VideoCompositionOperation.Frame frameOperation = assertInstanceOf(VideoCompositionOperation.Frame.class,
                capturedOperation());
        assertEquals(0.5, frameOperation.frameAtSeconds());
    }

    @Test
    void trimCarriesTheRequestedSubtitleCues() throws Exception {
        MediaAsset composed = composed("video/mp4", null, null);
        when(service.compose(any())).thenReturn(composed);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"trim","assetIds":["%s"],"startSeconds":0.0,"endSeconds":2.0,
                                 "subtitles":{"cues":[
                                   {"startMs":0,"endMs":800,"text":"First line"},
                                   {"startMs":800,"endMs":1600,"text":"Second line"}]}}
                                """.formatted(FIRST_ASSET.value())))
                .andExpect(status().isCreated());

        VideoCompositionOperation.Trim trim = assertInstanceOf(VideoCompositionOperation.Trim.class,
                capturedOperation());
        assertEquals(List.of(new VideoSubtitles.Cue(0L, 800L, "First line"),
                new VideoSubtitles.Cue(800L, 1600L, "Second line")), trim.subtitles().cues());
    }

    @Test
    void rejectsSubtitlesForAFrame() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"frame","assetIds":["%s"],"frameAtSeconds":0.5,
                                 "subtitles":{"cues":[{"startMs":0,"endMs":500,"text":"Frame cue"}]}}
                                """.formatted(FIRST_ASSET.value())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsACueThatDoesNotAdvance() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"concat","assetIds":["%s","%s"],
                                 "subtitles":{"cues":[{"startMs":900,"endMs":900,"text":"Stuck"}]}}
                                """.formatted(FIRST_ASSET.value(), SECOND_ASSET.value())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsAnEmptyCueList() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"concat","assetIds":["%s","%s"],"subtitles":{"cues":[]}}
                                """.formatted(FIRST_ASSET.value(), SECOND_ASSET.value())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsAnUnknownOperation() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"overlay","assetIds":["%s"]}
                                """.formatted(FIRST_ASSET.value())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsAMissingOperation() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"assetIds":["%s"]}
                                """.formatted(FIRST_ASSET.value())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsAnEmptyAssetList() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"concat","assetIds":[]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsMoreAssetIdsThanTheConcatLimit() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"concat","assetIds":["%s","%s","%s","%s","%s","%s","%s","%s",
                                 "%s","%s","%s"]}
                                """.formatted(FIRST_ASSET.value(), FIRST_ASSET.value(), FIRST_ASSET.value(),
                                FIRST_ASSET.value(), FIRST_ASSET.value(), FIRST_ASSET.value(),
                                FIRST_ASSET.value(), FIRST_ASSET.value(), FIRST_ASSET.value(),
                                FIRST_ASSET.value(), FIRST_ASSET.value())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsTrimWithoutAnEnd() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"trim","assetIds":["%s"],"startSeconds":0.5}
                                """.formatted(FIRST_ASSET.value())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsATrimWindowThatDoesNotAdvance() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"trim","assetIds":["%s"],"startSeconds":1.0,"endSeconds":1.0}
                                """.formatted(FIRST_ASSET.value())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsATrimWithMoreThanOneInput() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"trim","assetIds":["%s","%s"],"startSeconds":0.0,"endSeconds":1.0}
                                """.formatted(FIRST_ASSET.value(), SECOND_ASSET.value())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsANegativeTimestamp() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"frame","assetIds":["%s"],"frameAtSeconds":-0.5}
                                """.formatted(FIRST_ASSET.value())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void rejectsAnAssetIdThatIsNotAUuid() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"frame","assetIds":["not-an-id"],"frameAtSeconds":0.0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void mapsAMissingSourceTo404() throws Exception {
        when(service.compose(any())).thenThrow(new BizException(CommunalErrorCode.NOT_FOUND,
                FIRST_ASSET.value()));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"frame","assetIds":["%s"],"frameAtSeconds":0.0}
                                """.formatted(FIRST_ASSET.value())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void mapsAnUnsupportedSourceMediaTypeTo422() throws Exception {
        when(service.compose(any())).thenThrow(new BizException(
                PluginErrorCode.VIDEO_COMPOSITION_MEDIA_UNSUPPORTED, "audio/mpeg"));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"frame","assetIds":["%s"],"frameAtSeconds":0.0}
                                """.formatted(FIRST_ASSET.value())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PLUGIN_4021"));
    }

    @Test
    void mapsAFailedFfmpegRunTo422() throws Exception {
        when(service.compose(any())).thenThrow(new BizException(
                PluginErrorCode.VIDEO_COMPOSITION_PROCESS_FAILED, "exit:1"));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"frame","assetIds":["%s"],"frameAtSeconds":0.0}
                                """.formatted(FIRST_ASSET.value())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PLUGIN_4024"));
    }

    @Test
    void mapsAnUnavailableFfmpegTo503() throws Exception {
        when(service.compose(any())).thenThrow(new BizException(
                PluginErrorCode.VIDEO_COMPOSITION_EXECUTABLE_UNAVAILABLE, "ffmpeg"));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/video-compositions")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operation":"frame","assetIds":["%s"],"frameAtSeconds":0.0}
                                """.formatted(FIRST_ASSET.value())))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("PLUGIN_4026"));
    }

    private VideoCompositionOperation capturedOperation() {
        ArgumentCaptor<VideoCompositionOperation> captor = ArgumentCaptor.forClass(VideoCompositionOperation.class);
        verify(service).compose(captor.capture());
        return captor.getValue();
    }

    private static MediaAsset composed(String mediaType, Integer width, Integer height) {
        return new MediaAsset(Id.generate(), TASK_ID, CANVAS_ID, "memory://assets/composed", mediaType, 2048L,
                width, height, null, SHA256, NOW);
    }
}
