package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.CanvasShare;
import cn.tolim.righthand.domain.canvas.CanvasShareField;
import cn.tolim.righthand.domain.canvas.ShareRepository;
import cn.tolim.righthand.canvas.transfer.CanvasShareService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class ShareControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Id CANVAS_ID = Id.of("22222222-2222-2222-2222-222222222222");
    private static final Id NODE_ID = Id.of("33333333-3333-3333-3333-333333333333");
    private static final Id EDGE_ID = Id.of("44444444-4444-4444-4444-444444444444");

    private final MutableClock clock = new MutableClock(NOW);
    private final Canvases canvases = new Canvases();
    private final Shares shares = new Shares();
    private final CanvasShareService shareService = new CanvasShareService(canvases, shares, canvases, clock);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ShareController(shareService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void createReturns201WithTheShareAndItsLocation() throws Exception {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));

        MvcResult result = mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/shares", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"expiresInSeconds\":3600}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists(HttpHeaders.LOCATION))
                .andExpect(jsonPath("$.canvasId").value(CANVAS_ID.value()))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.createdAt").value(NOW.toString()))
                .andExpect(jsonPath("$.expiresAt").value(NOW.plusSeconds(3600).toString()))
                .andExpect(jsonPath("$.fields.length()").value(4))
                .andExpect(jsonPath("$.fields[0]").value("title"))
                .andExpect(jsonPath("$.fields[3]").value("edges"))
                .andReturn();

        String shareId = JsonPath.read(result.getResponse().getContentAsString(), "$.shareId");
        assertEquals("/apis/right-hand.tolim.cn/v1/shares/" + shareId, result.getResponse().getHeader(HttpHeaders.LOCATION));
    }

    @Test
    void createStoresTheRequestedFieldWhitelist() throws Exception {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/shares", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"fields\":[\"nodes\",\"title\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fields.length()").value(2))
                .andExpect(jsonPath("$.fields[0]").value("title"))
                .andExpect(jsonPath("$.fields[1]").value("nodes"));
    }

    @Test
    void createRejectsAFieldOutsideTheWhitelist() throws Exception {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/shares", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"fields\":[\"title\",\"annotations\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ENUM_CODE.code()));
    }

    @Test
    void createRejectsAnEmptyFieldList() throws Exception {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/shares", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"fields\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
    }

    @Test
    void createWithoutABodyIssuesAPermanentShare() throws Exception {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/shares", CANVAS_ID.value()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.expiresAt").doesNotExist());
    }

    @Test
    void createRejectsAnExpiryBeyondThirtyDays() throws Exception {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/shares", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"expiresInSeconds\":" + (Duration.ofDays(30).toSeconds() + 1) + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
    }

    @Test
    void createRejectsANegativeExpiry() throws Exception {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/shares", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"expiresInSeconds\":-60}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
        assertTrue(shares.findByCanvas(CANVAS_ID).isEmpty());
    }

    @Test
    void createReturns404ForAMissingCanvas() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/shares", CANVAS_ID.value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.NOT_FOUND.code()));
    }

    @Test
    void listReturnsTheSharesOfTheCanvas() throws Exception {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/shares", CANVAS_ID.value())).andExpect(status().isCreated());
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/shares", CANVAS_ID.value())).andExpect(status().isCreated());

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/shares", CANVAS_ID.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shares.length()").value(2))
                .andExpect(jsonPath("$.shares[0].token").isNotEmpty());
    }

    @Test
    void listReturns404ForAMissingCanvas() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/shares", CANVAS_ID.value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.NOT_FOUND.code()));
    }

    @Test
    void revokeReturns204AndStaysIdempotent() throws Exception {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));
        CanvasShare share = shareService.create(CANVAS_ID, null, CanvasShareField.all());

        mockMvc.perform(delete("/apis/right-hand.tolim.cn/v1/shares/{shareId}", share.shareId().value()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        mockMvc.perform(delete("/apis/right-hand.tolim.cn/v1/shares/{shareId}", share.shareId().value()))
                .andExpect(status().isNoContent());
        assertTrue(shares.findByToken(share.token()).isEmpty());
    }

    @Test
    void resolveReturnsTheCanvasViewOfTheSharedCanvas() throws Exception {
        canvases.store(new Canvas(CANVAS_ID, 5,
                List.of(new CanvasNode(NODE_ID, "text", 1, 2, 30, 40, Map.of("label", "hello"))), List.of()));
        canvases.store(CANVAS_ID, new CanvasDocument("Board", Map.of("x", 1, "y", 2, "zoom", 3)));
        CanvasShare share = shareService.create(CANVAS_ID, null, CanvasShareField.all());

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/shares/{token}", share.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canvasId").value(CANVAS_ID.value()))
                .andExpect(jsonPath("$.title").value("Board"))
                .andExpect(jsonPath("$.version").value(5))
                .andExpect(jsonPath("$.viewport.zoom").value(3))
                .andExpect(jsonPath("$.nodes[0].id").value(NODE_ID.value()))
                .andExpect(jsonPath("$.nodes[0].data.label").value("hello"));
    }

    @Test
    void resolveHidesTheTitleAndViewportOutsideTheWhitelist() throws Exception {
        canvases.store(new Canvas(CANVAS_ID, 5,
                List.of(new CanvasNode(NODE_ID, "text", 1, 2, 30, 40, Map.of("label", "hello"))),
                List.of(new CanvasEdge(EDGE_ID, NODE_ID, NODE_ID, "arrow", Map.of()))));
        canvases.store(CANVAS_ID, new CanvasDocument("Board", Map.of("x", 1, "y", 2, "zoom", 3)));
        CanvasShare share = shareService.create(CANVAS_ID, null, Set.of(CanvasShareField.NODES));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/shares/{token}", share.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canvasId").value(CANVAS_ID.value()))
                .andExpect(jsonPath("$.version").value(5))
                .andExpect(jsonPath("$.title").doesNotExist())
                .andExpect(jsonPath("$.viewport").doesNotExist())
                .andExpect(jsonPath("$.nodes.length()").value(1))
                .andExpect(jsonPath("$.nodes[0].data.label").value("hello"))
                .andExpect(jsonPath("$.edges.length()").value(0));
    }

    @Test
    void resolveHidesNodesAndEdgesOutsideTheWhitelist() throws Exception {
        canvases.store(new Canvas(CANVAS_ID, 5,
                List.of(new CanvasNode(NODE_ID, "text", 1, 2, 30, 40, Map.of("label", "hello"))), List.of()));
        canvases.store(CANVAS_ID, new CanvasDocument("Board", Map.of("x", 1, "y", 2, "zoom", 3)));
        CanvasShare share = shareService.create(CANVAS_ID, null,
                Set.of(CanvasShareField.TITLE, CanvasShareField.VIEWPORT));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/shares/{token}", share.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Board"))
                .andExpect(jsonPath("$.viewport.zoom").value(3))
                .andExpect(jsonPath("$.nodes.length()").value(0))
                .andExpect(jsonPath("$.edges.length()").value(0));
    }

    @Test
    void resolveReturns410OnceTheShareExpired() throws Exception {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));
        CanvasShare share = shareService.create(CANVAS_ID, 60L, CanvasShareField.all());
        clock.advance(Duration.ofSeconds(60));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/shares/{token}", share.token()))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.SHARE_EXPIRED.code()));
    }

    @Test
    void resolveReturns404ForAnUnknownToken() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/shares/{token}", "a".repeat(43)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.NOT_FOUND.code()));
    }

    private static final class Canvases implements CanvasRepository, CanvasDocumentRepository {

        private final Map<Id, Canvas> canvases = new LinkedHashMap<>();
        private final Map<Id, CanvasDocument> documents = new LinkedHashMap<>();

        @Override
        public Optional<Canvas> findById(Id canvasId) {
            return Optional.ofNullable(canvases.get(canvasId));
        }

        @Override
        public List<Canvas> findAll(int limit, int offset) {
            return List.copyOf(canvases.values());
        }

        @Override
        public long count() {
            return canvases.size();
        }

        @Override
        public void save(Canvas canvas, long expectedVersion) {
            canvases.put(canvas.id(), canvas);
        }

        @Override
        public void delete(Id canvasId) {
            canvases.remove(canvasId);
        }

        @Override
        public Optional<CanvasDocument> findByCanvasId(Id canvasId) {
            return Optional.ofNullable(documents.get(canvasId));
        }

        @Override
        public void save(Id canvasId, CanvasDocument document, long expectedVersion) {
            documents.put(canvasId, document);
        }

        void store(Canvas canvas) {
            canvases.put(canvas.id(), canvas);
        }

        void store(Id canvasId, CanvasDocument document) {
            documents.put(canvasId, document);
        }
    }

    private static final class Shares implements ShareRepository {

        private final Map<String, CanvasShare> byToken = new LinkedHashMap<>();

        @Override
        public void save(CanvasShare share) {
            byToken.put(share.token(), share);
        }

        @Override
        public Optional<CanvasShare> findByToken(String token) {
            return Optional.ofNullable(byToken.get(token));
        }

        @Override
        public List<CanvasShare> findByCanvas(Id canvasId) {
            List<CanvasShare> found = new ArrayList<>();
            for (CanvasShare share : byToken.values()) {
                if (canvasId.equals(share.canvasId())) {
                    found.add(share);
                }
            }
            return found;
        }

        @Override
        public boolean revoke(Id shareId) {
            return byToken.values().removeIf(share -> shareId.equals(share.shareId()));
        }
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
