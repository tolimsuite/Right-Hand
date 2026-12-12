package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.canvas.world.WorldSceneService;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.storyboard.Storyboard;
import cn.tolim.righthand.domain.storyboard.StoryboardScene;
import cn.tolim.righthand.domain.storyboard.StoryboardStatus;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WorldControllerTest {

    private static final String API_BASE = "/apis/right-hand.tolim.cn/v1/canvases";
    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final Id CANVAS_ID = Id.of("11111111-1111-1111-1111-111111111111");
    private static final Id OTHER_CANVAS_ID = Id.of("22222222-2222-2222-2222-222222222222");

    private final InMemoryCanvasFixture canvases = new InMemoryCanvasFixture();
    private final InMemoryStoryboardStore storyboards = new InMemoryStoryboardStore();
    private final InMemoryWorldSceneStore worldScenes = new InMemoryWorldSceneStore();
    private final WorldSceneService service = new WorldSceneService(canvases, storyboards, worldScenes,
            new ObjectMapper(), Clock.fixed(NOW, ZoneOffset.UTC));
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new WorldController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @BeforeEach
    void seedCanvas() {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));
        canvases.store(new Canvas(OTHER_CANVAS_ID, 0, List.of(), List.of()));
    }

    @Test
    void createReturns201WithItsLocationAndTheSceneDocument() throws Exception {
        MvcResult result = mockMvc.perform(post(worldScenesPath())
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Rooftop\",\"sceneJson\":{\"environment\":{\"timeOfDay\":\"night\"},"
                                + "\"characters\":[{\"name\":\"hero\"}],\"camera\":{\"angle\":\"wide\"}}}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Rooftop"))
                .andExpect(jsonPath("$.canvasId").value(CANVAS_ID.value()))
                .andExpect(jsonPath("$.sceneJson.environment.timeOfDay").value("night"))
                .andExpect(jsonPath("$.sceneJson.characters[0].name").value("hero"))
                .andExpect(jsonPath("$.sceneJson.camera.angle").value("wide"))
                .andReturn();

        String worldSceneId = JsonPath.read(result.getResponse().getContentAsString(), "$.worldSceneId");
        assertEquals(worldScenesPath() + "/" + worldSceneId, result.getResponse().getHeader("Location"));
    }

    @Test
    void createRejectsUnknownCanvasesAndMalformedDocuments() throws Exception {
        mockMvc.perform(post(API_BASE + "/" + Id.generate().value() + "/world-scenes")
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Rooftop\",\"sceneJson\":{}}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.CANVAS_NOT_FOUND.code()));

        mockMvc.perform(post(worldScenesPath())
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Rooftop\",\"sceneJson\":{\"environment\":\"sunset\"}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));

        mockMvc.perform(post(worldScenesPath())
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Rooftop\",\"sceneJson\":{\"characters\":[\"hero\"]}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));

        mockMvc.perform(post(worldScenesPath())
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Rooftop\",\"sceneJson\":{\"notes\":\"" + "x".repeat(70_000) + "\"}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
    }

    @Test
    void storyboardAssociationMustBelongToTheSameCanvas() throws Exception {
        Storyboard otherBoard = new Storyboard(Id.generate(), OTHER_CANVAS_ID, "Other", StoryboardStatus.DRAFT,
                NOW, NOW);
        storyboards.seed(otherBoard);
        Id foreignSceneId = Id.generate();
        storyboards.seedScene(new StoryboardScene(foreignSceneId, otherBoard.storyboardId(), 0, "Scene", null,
                Map.of(), NOW, NOW));

        mockMvc.perform(post(worldScenesPath())
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Rooftop\",\"sceneJson\":{},\"storyboardSceneId\":\""
                                + Id.generate().value() + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.NOT_FOUND.code()));

        mockMvc.perform(post(worldScenesPath())
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Rooftop\",\"sceneJson\":{},\"storyboardSceneId\":\""
                                + foreignSceneId.value() + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
    }

    @Test
    void listReturnsPageMetadataAndDetailReturnsTheScene() throws Exception {
        String first = createScene("One");
        createScene("Two");

        mockMvc.perform(get(worldScenesPath()).param("page", "0").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.items.length()").value(1));

        mockMvc.perform(get(worldScenesPath() + "/" + first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.worldSceneId").value(first))
                .andExpect(jsonPath("$.name").value("One"));
    }

    @Test
    void replaceRewritesTheDocumentAndClearsTheAssociation() throws Exception {
        Storyboard board = new Storyboard(Id.generate(), CANVAS_ID, "Board", StoryboardStatus.DRAFT, NOW, NOW);
        storyboards.seed(board);
        Id sceneId = Id.generate();
        storyboards.seedScene(new StoryboardScene(sceneId, board.storyboardId(), 0, "Scene", null, Map.of(),
                NOW, NOW));
        String worldSceneId = createScene("Rooftop", ",\"storyboardSceneId\":\"" + sceneId.value() + "\"");

        mockMvc.perform(put(worldScenesPath() + "/" + worldSceneId)
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Rooftop night\",\"sceneJson\":{\"camera\":{\"move\":\"dolly\"}}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Rooftop night"))
                .andExpect(jsonPath("$.sceneJson.camera.move").value("dolly"))
                .andExpect(jsonPath("$.storyboardSceneId").value(Matchers.nullValue()));
    }

    @Test
    void deleteAndRepeatedDeleteReturn204And404() throws Exception {
        String worldSceneId = createScene("Rooftop");

        mockMvc.perform(delete(worldScenesPath() + "/" + worldSceneId))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete(worldScenesPath() + "/" + worldSceneId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.NOT_FOUND.code()));
    }

    private String createScene(String name) throws Exception {
        return createScene(name, "");
    }

    private String createScene(String name, String extraFields) throws Exception {
        MvcResult result = mockMvc.perform(post(worldScenesPath())
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"sceneJson\":{\"environment\":{}}" + extraFields
                                + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.worldSceneId");
    }

    private static String worldScenesPath() {
        return API_BASE + "/" + CANVAS_ID.value() + "/world-scenes";
    }
}
