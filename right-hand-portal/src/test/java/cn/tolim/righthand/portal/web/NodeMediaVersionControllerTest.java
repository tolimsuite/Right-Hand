package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.canvas.node.NodeMediaVersionService;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.NodeMediaVersion;
import cn.tolim.righthand.domain.canvas.NodeMediaVersionRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class NodeMediaVersionControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Id CANVAS_ID = Id.of("11111111-1111-1111-1111-111111111111");
    private static final Id NODE_ID = Id.of("22222222-2222-2222-2222-222222222222");
    private static final Id ASSET_ID = Id.of("33333333-3333-3333-3333-333333333333");

    private final Canvases canvases = new Canvases();
    private final Versions versions = new Versions();
    private final NodeMediaVersionService versionService = new NodeMediaVersionService(canvases, versions,
            Clock.fixed(NOW, ZoneOffset.UTC));
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new NodeMediaVersionController(versionService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void recordReturns201WithTheNextVersionAndItsLocation() throws Exception {
        canvases.store(CANVAS_ID);

        MvcResult first = mockMvc.perform(post(mediaPath())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"assetId":"%s","mediaType":"image/png","createdBy":"author"}
                                """.formatted(ASSET_ID.value())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.canvasId").value(CANVAS_ID.value()))
                .andExpect(jsonPath("$.nodeId").value(NODE_ID.value()))
                .andExpect(jsonPath("$.assetId").value(ASSET_ID.value()))
                .andExpect(jsonPath("$.mediaType").value("image/png"))
                .andExpect(jsonPath("$.createdBy").value("author"))
                .andExpect(jsonPath("$.createdAt").value(NOW.toString()))
                .andReturn();
        String mediaVersionId = JsonPath.read(first.getResponse().getContentAsString(), "$.mediaVersionId");
        assertEquals(mediaPath() + "/" + mediaVersionId, first.getResponse().getHeader("Location"));

        mockMvc.perform(post(mediaPath())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"assetId":"%s","mediaType":"image/png"}
                                """.formatted(Id.generate().value())))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.createdBy").doesNotExist());
    }

    @Test
    void recordRejectsMalformedPayloads() throws Exception {
        canvases.store(CANVAS_ID);

        mockMvc.perform(post(mediaPath())
                        .contentType(APPLICATION_JSON)
                        .content("{\"assetId\":\"not-a-uuid\",\"mediaType\":\"image/png\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
        mockMvc.perform(post(mediaPath())
                        .contentType(APPLICATION_JSON)
                        .content("{\"assetId\":\"" + ASSET_ID.value() + "\",\"mediaType\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
        mockMvc.perform(post(mediaPath())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"assetId":"%s","mediaType":"image/png","createdBy":"%s"}
                                """.formatted(ASSET_ID.value(), "c".repeat(129))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
    }

    @Test
    void recordRejectsAnUnknownCanvas() throws Exception {
        mockMvc.perform(post(mediaPath())
                        .contentType(APPLICATION_JSON)
                        .content("{\"assetId\":\"" + ASSET_ID.value() + "\",\"mediaType\":\"image/png\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.CANVAS_NOT_FOUND.code()));
    }

    @Test
    void listReturnsTheNewestVersionsFirstWithPageMetadata() throws Exception {
        canvases.store(CANVAS_ID);
        versionService.record(CANVAS_ID, NODE_ID, ASSET_ID, "image/png", "author");
        versionService.record(CANVAS_ID, NODE_ID, ASSET_ID, "image/png", "author");
        versionService.record(CANVAS_ID, NODE_ID, ASSET_ID, "image/png", "author");

        mockMvc.perform(get(mediaPath()).param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].version").value(3))
                .andExpect(jsonPath("$.items[1].version").value(2));
        mockMvc.perform(get(mediaPath()).param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasNext").value(false))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].version").value(1));
    }

    @Test
    void listRejectsAnUnknownCanvasOrAnUnparsableSize() throws Exception {
        mockMvc.perform(get(mediaPath()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.CANVAS_NOT_FOUND.code()));

        canvases.store(CANVAS_ID);
        mockMvc.perform(get(mediaPath()).param("size", "lots"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
        mockMvc.perform(get(mediaPath()).param("page", "0").param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
    }

    private static String mediaPath() {
        return "/apis/right-hand.tolim.cn/v1/canvases/" + CANVAS_ID.value() + "/nodes/" + NODE_ID.value() + "/media-versions";
    }

    private static final class Canvases implements CanvasRepository {

        private final Map<Id, Canvas> stored = new LinkedHashMap<>();

        void store(Id canvasId) {
            stored.put(canvasId, new Canvas(canvasId, 0, List.of(), List.of()));
        }

        @Override
        public Optional<Canvas> findById(Id canvasId) {
            return Optional.ofNullable(stored.get(canvasId));
        }

        @Override
        public List<Canvas> findAll(int limit, int offset) {
            return List.copyOf(stored.values());
        }

        @Override
        public long count() {
            return stored.size();
        }

        @Override
        public void save(Canvas canvas, long expectedVersion) {
            stored.put(canvas.id(), canvas);
        }

        @Override
        public void delete(Id canvasId) {
            stored.remove(canvasId);
        }
    }

    private static final class Versions implements NodeMediaVersionRepository {

        private final List<NodeMediaVersion> stored = new ArrayList<>();

        @Override
        public void save(NodeMediaVersion version) {
            stored.add(version);
        }

        @Override
        public int maxVersion(Id canvasId, Id nodeId) {
            return stored.stream()
                    .filter(version -> version.nodeId().equals(nodeId))
                    .mapToInt(NodeMediaVersion::version)
                    .max()
                    .orElse(0);
        }

        @Override
        public List<NodeMediaVersion> findByNode(Id canvasId, Id nodeId, int limit, int offset) {
            List<NodeMediaVersion> found = stored.stream()
                    .filter(version -> version.nodeId().equals(nodeId))
                    .sorted(Comparator.comparingInt(NodeMediaVersion::version).reversed())
                    .toList();
            return found.subList(Math.min(offset, found.size()), Math.min(offset + limit, found.size()));
        }

        @Override
        public long countByNode(Id canvasId, Id nodeId) {
            return stored.stream().filter(version -> version.nodeId().equals(nodeId)).count();
        }

        @Override
        public int pruneBelow(Id canvasId, Id nodeId, int oldestKeptVersion) {
            int before = stored.size();
            stored.removeIf(version -> version.nodeId().equals(nodeId) && version.version() < oldestKeptVersion);
            return before - stored.size();
        }
    }
}
