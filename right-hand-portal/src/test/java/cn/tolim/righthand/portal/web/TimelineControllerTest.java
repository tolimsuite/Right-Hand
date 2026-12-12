package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.canvas.timeline.TimelineService;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TimelineControllerTest {

    private static final String BASE = "/apis/right-hand.tolim.cn/v1/canvases";
    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final Id CANVAS_ID = Id.of("11111111-1111-1111-1111-111111111111");

    private final InMemoryCanvasFixture canvases = new InMemoryCanvasFixture();
    private final InMemoryTimelineTrackStore tracks = new InMemoryTimelineTrackStore();
    private final InMemoryTimelineClipStore clips = new InMemoryTimelineClipStore();
    private final TimelineService service = new TimelineService(canvases, tracks, clips,
            Clock.fixed(NOW, ZoneOffset.UTC));
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new TimelineController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @BeforeEach
    void seedCanvas() {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));
    }

    @Test
    void createTrackReturns201WithItsLocationAndAppendsOrdinals() throws Exception {
        String videoTrackId = createTrack("video");
        String audioTrackId = createTrack("audio");

        mockMvc.perform(get(timelinePath()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].trackId").value(videoTrackId))
                .andExpect(jsonPath("$.items[0].ordinal").value(0))
                .andExpect(jsonPath("$.items[1].trackId").value(audioTrackId))
                .andExpect(jsonPath("$.items[1].ordinal").value(1));
    }

    @Test
    void createTrackRejectsUnknownCanvasesAndInvalidTypes() throws Exception {
        mockMvc.perform(post(BASE + "/" + Id.generate().value() + "/timeline/tracks")
                        .contentType(APPLICATION_JSON)
                        .content("{\"trackType\":\"video\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.CANVAS_NOT_FOUND.code()));

        mockMvc.perform(post(timelinePath() + "/tracks")
                        .contentType(APPLICATION_JSON)
                        .content("{\"trackType\":\"effect\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ENUM_CODE.code()));
    }

    @Test
    void clipsOnTheSameTrackMayNotOverlap() throws Exception {
        String trackId = createTrack("video");
        MvcResult created = mockMvc.perform(post(tracksPath(trackId) + "/clips")
                        .contentType(APPLICATION_JSON)
                        .content("{\"startMs\":1000,\"endMs\":3000}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.startMs").value(1000))
                .andReturn();
        String clipId = JsonPath.read(created.getResponse().getContentAsString(), "$.clipId");
        assertEquals(tracksPath(trackId) + "/clips/" + clipId, created.getResponse().getHeader("Location"));

        mockMvc.perform(post(tracksPath(trackId) + "/clips")
                        .contentType(APPLICATION_JSON)
                        .content("{\"startMs\":2000,\"endMs\":4000}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.CONFLICT.code()));

        mockMvc.perform(post(tracksPath(trackId) + "/clips")
                        .contentType(APPLICATION_JSON)
                        .content("{\"startMs\":3000,\"endMs\":5000}"))
                .andExpect(status().isCreated());
    }

    @Test
    void clipUpdatesExcludeTheClipItselfFromTheOverlapCheck() throws Exception {
        String trackId = createTrack("video");
        String clipId = createClip(trackId, "{\"startMs\":0,\"endMs\":1000}");

        mockMvc.perform(patch(tracksPath(trackId) + "/clips/" + clipId)
                        .contentType(APPLICATION_JSON)
                        .content("{\"endMs\":1500}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.endMs").value(1500));

        createClip(trackId, "{\"startMs\":2000,\"endMs\":3000}");
        mockMvc.perform(patch(tracksPath(trackId) + "/clips/" + clipId)
                        .contentType(APPLICATION_JSON)
                        .content("{\"endMs\":2500}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.CONFLICT.code()));
    }

    @Test
    void subtitleTracksRequireSubtitleText() throws Exception {
        String subtitleTrackId = createTrack("subtitle");
        String videoTrackId = createTrack("video");

        mockMvc.perform(post(tracksPath(subtitleTrackId) + "/clips")
                        .contentType(APPLICATION_JSON)
                        .content("{\"startMs\":0,\"endMs\":1000}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));

        mockMvc.perform(post(tracksPath(videoTrackId) + "/clips")
                        .contentType(APPLICATION_JSON)
                        .content("{\"startMs\":0,\"endMs\":1000,\"subtitleText\":\"hello\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post(tracksPath(subtitleTrackId) + "/clips")
                        .contentType(APPLICATION_JSON)
                        .content("{\"startMs\":0,\"endMs\":1000,\"subtitleText\":\"hello\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subtitleText").value("hello"));
    }

    @Test
    void listNestsClipsUnderTheirTrack() throws Exception {
        String videoTrackId = createTrack("video");
        createClip(videoTrackId, "{\"startMs\":0,\"endMs\":1000}");
        createClip(videoTrackId, "{\"startMs\":1000,\"endMs\":2000}");

        mockMvc.perform(get(timelinePath()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].trackId").value(videoTrackId))
                .andExpect(jsonPath("$.items[0].trackType").value("video"))
                .andExpect(jsonPath("$.items[0].clips.length()").value(2))
                .andExpect(jsonPath("$.items[0].clips[1].startMs").value(1000));
    }

    @Test
    void unknownTracksAndClipsReturn404() throws Exception {
        String trackId = createTrack("video");
        String clipId = createClip(trackId, "{\"startMs\":0,\"endMs\":1000}");

        mockMvc.perform(post(tracksPath(Id.generate().value()) + "/clips")
                        .contentType(APPLICATION_JSON)
                        .content("{\"startMs\":0,\"endMs\":1000}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.NOT_FOUND.code()));

        mockMvc.perform(delete(tracksPath(trackId) + "/clips/" + Id.generate().value()))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete(tracksPath(trackId) + "/clips/" + clipId))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete(tracksPath(trackId)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(timelinePath()))
                .andExpect(jsonPath("$.total").value(0));
    }

    private String createTrack(String trackType) throws Exception {
        MvcResult result = mockMvc.perform(post(timelinePath() + "/tracks")
                        .contentType(APPLICATION_JSON)
                        .content("{\"trackType\":\"" + trackType + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String trackId = JsonPath.read(result.getResponse().getContentAsString(), "$.trackId");
        assertEquals(tracksPath(trackId), result.getResponse().getHeader("Location"));
        return trackId;
    }

    private String createClip(String trackId, String body) throws Exception {
        MvcResult result = mockMvc.perform(post(tracksPath(trackId) + "/clips")
                        .contentType(APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.clipId");
    }

    private static String timelinePath() {
        return BASE + "/" + CANVAS_ID.value() + "/timeline";
    }

    private static String tracksPath(String trackId) {
        return timelinePath() + "/tracks/" + trackId;
    }
}
