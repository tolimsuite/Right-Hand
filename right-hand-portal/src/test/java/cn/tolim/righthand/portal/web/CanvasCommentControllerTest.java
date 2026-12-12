package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.collaboration.CanvasCommentService;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasComment;
import cn.tolim.righthand.domain.canvas.CanvasCommentRepository;
import cn.tolim.righthand.domain.canvas.CanvasCommentStatus;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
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

class CanvasCommentControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Id CANVAS_ID = Id.of("11111111-1111-1111-1111-111111111111");
    private static final Id NODE_ID = Id.of("22222222-2222-2222-2222-222222222222");

    private final MutableClock clock = new MutableClock(NOW);
    private final Canvases canvases = new Canvases();
    private final Comments comments = new Comments();
    private final CanvasCommentService commentService = new CanvasCommentService(canvases, comments, clock);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new CanvasCommentController(commentService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void createReturns201WithTheStoredCommentAndItsLocation() throws Exception {
        canvases.store(CANVAS_ID);

        MvcResult result = mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"nodeId":"%s","authorId":"author","body":"hello"}
                                """.formatted(NODE_ID.value())))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.canvasId").value(CANVAS_ID.value()))
                .andExpect(jsonPath("$.nodeId").value(NODE_ID.value()))
                .andExpect(jsonPath("$.parentId").doesNotExist())
                .andExpect(jsonPath("$.authorId").value("author"))
                .andExpect(jsonPath("$.status").value("open"))
                .andExpect(jsonPath("$.createdAt").value(NOW.toString()))
                .andReturn();

        String commentId = JsonPath.read(result.getResponse().getContentAsString(), "$.commentId");
        assertEquals("/apis/right-hand.tolim.cn/v1/canvases/" + CANVAS_ID.value() + "/comments/" + commentId,
                result.getResponse().getHeader("Location"));
    }

    @Test
    void createWithAParentRecordsAReply() throws Exception {
        canvases.store(CANVAS_ID);
        CanvasComment root = commentService.create(CANVAS_ID, NODE_ID, "author", "hello");

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"parentId":"%s","authorId":"reviewer","body":"agreed"}
                                """.formatted(root.commentId().value())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.parentId").value(root.commentId().value()))
                .andExpect(jsonPath("$.nodeId").value(NODE_ID.value()));

        assertEquals(2, comments.stored.size());
    }

    @Test
    void createRejectsABlankAuthorOrBody() throws Exception {
        canvases.store(CANVAS_ID);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"authorId\":\" \",\"body\":\"hello\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"authorId\":\"author\",\"body\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
    }

    @Test
    void createRejectsAnOverlongBody() throws Exception {
        canvases.store(CANVAS_ID);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"authorId":"author","body":"%s"}
                                """.formatted("b".repeat(4001))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
    }

    @Test
    void createRejectsUnknownCanvasesParentsAndIdentifiers() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"authorId\":\"author\",\"body\":\"hello\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.CANVAS_NOT_FOUND.code()));

        canvases.store(CANVAS_ID);
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"parentId":"%s","authorId":"author","body":"hello"}
                                """.formatted(Id.generate().value())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.NOT_FOUND.code()));
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"nodeId\":\"not-a-uuid\",\"authorId\":\"author\",\"body\":\"hello\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
    }

    @Test
    void listFiltersByNodeAndStatusWithPageMetadata() throws Exception {
        canvases.store(CANVAS_ID);
        commentService.create(CANVAS_ID, NODE_ID, "author", "first");
        clock.advance(Duration.ofSeconds(1));
        CanvasComment second = commentService.create(CANVAS_ID, null, "author", "second");
        clock.advance(Duration.ofSeconds(1));
        commentService.create(CANVAS_ID, NODE_ID, "author", "third");

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments", CANVAS_ID.value())
                        .param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].body").value("third"));
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments", CANVAS_ID.value())
                        .param("nodeId", NODE_ID.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].nodeId").value(NODE_ID.value()));

        commentService.resolve(CANVAS_ID, second.commentId());
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments", CANVAS_ID.value())
                        .param("status", "resolved"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].commentId").value(second.commentId().value()));
    }

    @Test
    void listRejectsAnUnknownStatusOrAnUnparsablePage() throws Exception {
        canvases.store(CANVAS_ID);

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments", CANVAS_ID.value())
                        .param("status", "archived"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ENUM_CODE.code()));
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments", CANVAS_ID.value()).param("page", "first"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments", CANVAS_ID.value()).param("size", "201"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
    }

    @Test
    void resolveReturns200AndIsIdempotent() throws Exception {
        canvases.store(CANVAS_ID);
        CanvasComment comment = commentService.create(CANVAS_ID, null, "author", "hello");

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments/{commentId}/resolve", CANVAS_ID.value(),
                        comment.commentId().value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("resolved"))
                .andExpect(jsonPath("$.updatedAt").value(NOW.toString()));
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments/{commentId}/resolve", CANVAS_ID.value(),
                        comment.commentId().value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("resolved"));
    }

    @Test
    void resolveAndDeleteReturn404ForUnknownComments() throws Exception {
        canvases.store(CANVAS_ID);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments/{commentId}/resolve", CANVAS_ID.value(),
                        Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.NOT_FOUND.code()));
        mockMvc.perform(delete("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments/{commentId}", CANVAS_ID.value(),
                        Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.NOT_FOUND.code()));
    }

    @Test
    void deleteReturns204AndRemovesTheComment() throws Exception {
        canvases.store(CANVAS_ID);
        CanvasComment comment = commentService.create(CANVAS_ID, null, "author", "hello");

        mockMvc.perform(delete("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/comments/{commentId}", CANVAS_ID.value(),
                        comment.commentId().value()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertTrue(comments.findById(CANVAS_ID, comment.commentId()).isEmpty());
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

    private static final class Comments implements CanvasCommentRepository {

        private final List<CanvasComment> stored = new ArrayList<>();

        @Override
        public void save(CanvasComment comment) {
            stored.add(comment);
        }

        @Override
        public Optional<CanvasComment> findById(Id canvasId, Id commentId) {
            return stored.stream().filter(comment -> comment.commentId().equals(commentId)).findFirst();
        }

        @Override
        public List<CanvasComment> findByCanvas(Id canvasId, Id nodeId, CanvasCommentStatus status, int limit,
                                                int offset) {
            List<CanvasComment> filtered = stored.stream()
                    .filter(comment -> nodeId == null || nodeId.equals(comment.nodeId()))
                    .filter(comment -> status == null || status == comment.status())
                    .sorted((left, right) -> right.createdAt().compareTo(left.createdAt()))
                    .toList();
            return filtered.subList(Math.min(offset, filtered.size()),
                    Math.min(offset + limit, filtered.size()));
        }

        @Override
        public long countByCanvas(Id canvasId, Id nodeId, CanvasCommentStatus status) {
            return stored.stream()
                    .filter(comment -> nodeId == null || nodeId.equals(comment.nodeId()))
                    .filter(comment -> status == null || status == comment.status())
                    .count();
        }

        @Override
        public boolean updateStatus(Id canvasId, Id commentId, CanvasCommentStatus status, Instant updatedAt) {
            for (int index = 0; index < stored.size(); index++) {
                if (stored.get(index).commentId().equals(commentId)) {
                    stored.set(index, stored.get(index).resolvedAt(updatedAt));
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean delete(Id canvasId, Id commentId) {
            return stored.removeIf(comment -> comment.commentId().equals(commentId));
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
