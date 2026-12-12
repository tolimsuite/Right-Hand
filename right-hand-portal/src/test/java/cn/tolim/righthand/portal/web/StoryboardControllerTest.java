package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.canvas.storyboard.StoryboardService;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StoryboardControllerTest {

    private static final String BASE = "/apis/right-hand.tolim.cn/v1/canvases";
    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final Id CANVAS_ID = Id.of("11111111-1111-1111-1111-111111111111");

    private final InMemoryCanvasFixture canvases = new InMemoryCanvasFixture();
    private final InMemoryStoryboardStore storyboards = new InMemoryStoryboardStore();
    private final StoryboardService service = new StoryboardService(canvases, storyboards, new ObjectMapper(),
            Clock.fixed(NOW, ZoneOffset.UTC));
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new StoryboardController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @BeforeEach
    void seedCanvas() {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));
    }

    @Test
    void createReturns201WithItsLocationAndDraftStatus() throws Exception {
        MvcResult result = mockMvc.perform(post(storyboardsPath())
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"Opening\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Opening"))
                .andExpect(jsonPath("$.status").value("draft"))
                .andExpect(jsonPath("$.canvasId").value(CANVAS_ID.value()))
                .andReturn();

        String storyboardId = JsonPath.read(result.getResponse().getContentAsString(), "$.storyboardId");
        assertEquals(storyboardsPath() + "/" + storyboardId, result.getResponse().getHeader("Location"));
    }

    @Test
    void createRejectsUnknownCanvasesAndInvalidPayloads() throws Exception {
        mockMvc.perform(post(BASE + "/" + Id.generate().value() + "/storyboards")
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"Opening\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.CANVAS_NOT_FOUND.code()));

        mockMvc.perform(post(storyboardsPath())
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));

        mockMvc.perform(post(storyboardsPath())
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"Opening\",\"status\":\"paused\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ENUM_CODE.code()));
    }

    @Test
    void listReturnsPageMetadataForTheCanvas() throws Exception {
        createStoryboard("One");
        createStoryboard("Two");

        mockMvc.perform(get(storyboardsPath()).param("page", "0").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test
    void detailNestsScenesAndShotsAndMissingStoryboardsReturn404() throws Exception {
        String storyboardId = createStoryboard("Opening");
        String sceneId = createScene(storyboardId, "Scene A");
        String shotId = createShot(storyboardId, sceneId, "A lone rider");

        mockMvc.perform(get(storyboardPath(storyboardId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scenes.length()").value(1))
                .andExpect(jsonPath("$.scenes[0].shotJson.camera.angle").value("wide"))
                .andExpect(jsonPath("$.scenes[0].shots.length()").value(1))
                .andExpect(jsonPath("$.scenes[0].shots[0].shotId").value(shotId))
                .andExpect(jsonPath("$.scenes[0].shots[0].prompt").value("A lone rider"));

        mockMvc.perform(get(storyboardPath(Id.generate().value())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.NOT_FOUND.code()));
    }

    @Test
    void updateAndDeleteApplyToTheStoryboard() throws Exception {
        String storyboardId = createStoryboard("Opening");

        mockMvc.perform(patch(storyboardPath(storyboardId))
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"Renamed\",\"status\":\"active\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Renamed"))
                .andExpect(jsonPath("$.status").value("active"));

        mockMvc.perform(delete(storyboardPath(storyboardId)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(storyboardPath(storyboardId)))
                .andExpect(status().isNotFound());
    }

    @Test
    void shotsSupportCreateUpdateAndDeleteWithinAScene() throws Exception {
        String storyboardId = createStoryboard("Opening");
        String sceneId = createScene(storyboardId, "Scene A");
        String shotId = createShot(storyboardId, sceneId, "first");

        mockMvc.perform(patch(shotsPath(storyboardId, sceneId) + "/" + shotId)
                        .contentType(APPLICATION_JSON)
                        .content("{\"prompt\":\"first revised\",\"durationMs\":2500,\"status\":\"ready\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shots[0].prompt").value("first revised"))
                .andExpect(jsonPath("$.shots[0].durationMs").value(2500))
                .andExpect(jsonPath("$.shots[0].status").value("ready"));

        mockMvc.perform(delete(shotsPath(storyboardId, sceneId) + "/" + shotId))
                .andExpect(status().isNoContent());
        mockMvc.perform(get(storyboardPath(storyboardId)))
                .andExpect(jsonPath("$.scenes[0].shots.length()").value(0));
    }

    @Test
    void reorderScenesRequiresTheCompleteSetAndAppliesTheOrder() throws Exception {
        String storyboardId = createStoryboard("Opening");
        String first = createScene(storyboardId, "First");
        String second = createScene(storyboardId, "Second");

        mockMvc.perform(put(storyboardPath(storyboardId) + "/scenes/order")
                        .contentType(APPLICATION_JSON)
                        .content("{\"itemIds\":[\"" + first + "\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));

        mockMvc.perform(put(storyboardPath(storyboardId) + "/scenes/order")
                        .contentType(APPLICATION_JSON)
                        .content("{\"itemIds\":[\"" + second + "\",\"" + first + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scenes[0].sceneId").value(second))
                .andExpect(jsonPath("$.scenes[0].ordinal").value(0))
                .andExpect(jsonPath("$.scenes[1].sceneId").value(first))
                .andExpect(jsonPath("$.scenes[1].ordinal").value(1));
    }

    @Test
    void reorderShotsAppliesTheOrderWithinTheScene() throws Exception {
        String storyboardId = createStoryboard("Opening");
        String sceneId = createScene(storyboardId, "First");
        String first = createShot(storyboardId, sceneId, "one");
        String second = createShot(storyboardId, sceneId, "two");

        mockMvc.perform(put(shotsPath(storyboardId, sceneId) + "/order")
                        .contentType(APPLICATION_JSON)
                        .content("{\"itemIds\":[\"" + second + "\",\"" + first + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shots[0].shotId").value(second))
                .andExpect(jsonPath("$.shots[1].shotId").value(first));
    }

    @Test
    void scenePayloadsMustCarryAnObjectShotJsonWithinTheSizeLimit() throws Exception {
        String storyboardId = createStoryboard("Opening");

        mockMvc.perform(post(scenesPath(storyboardId))
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"Scene\",\"shotJson\":\"text\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));

        mockMvc.perform(post(scenesPath(storyboardId))
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"Scene\",\"shotJson\":{\"notes\":\"" + "x".repeat(70_000) + "\"}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));

        mockMvc.perform(post(scenesPath(storyboardId))
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"Scene\",\"shotJson\":{}}"))
                .andExpect(status().isCreated());
    }

    private String createStoryboard(String title) throws Exception {
        MvcResult result = mockMvc.perform(post(storyboardsPath())
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.storyboardId");
    }

    private String createScene(String storyboardId, String title) throws Exception {
        MvcResult result = mockMvc.perform(post(scenesPath(storyboardId))
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"shotJson\":{\"camera\":{\"angle\":\"wide\"}}}"))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.sceneId");
    }

    private String createShot(String storyboardId, String sceneId, String prompt) throws Exception {
        MvcResult result = mockMvc.perform(post(shotsPath(storyboardId, sceneId))
                        .contentType(APPLICATION_JSON)
                        .content("{\"prompt\":\"" + prompt + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String shotId = JsonPath.read(result.getResponse().getContentAsString(), "$.shotId");
        assertEquals(shotsPath(storyboardId, sceneId) + "/" + shotId,
                result.getResponse().getHeader("Location"));
        return shotId;
    }

    private static String storyboardsPath() {
        return BASE + "/" + CANVAS_ID.value() + "/storyboards";
    }

    private static String storyboardPath(String storyboardId) {
        return storyboardsPath() + "/" + storyboardId;
    }

    private static String scenesPath(String storyboardId) {
        return storyboardPath(storyboardId) + "/scenes";
    }

    private static String shotsPath(String storyboardId, String sceneId) {
        return scenesPath(storyboardId) + "/" + sceneId + "/shots";
    }
}
