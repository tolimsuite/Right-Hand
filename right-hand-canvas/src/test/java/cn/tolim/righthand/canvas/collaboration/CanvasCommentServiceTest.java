package cn.tolim.righthand.canvas.collaboration;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasComment;
import cn.tolim.righthand.domain.canvas.CanvasCommentRepository;
import cn.tolim.righthand.domain.canvas.CanvasCommentStatus;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

class CanvasCommentServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Id CANVAS_ID = Id.of("11111111-1111-1111-1111-111111111111");
    private static final Id NODE_ID = Id.of("22222222-2222-2222-2222-222222222222");

    private final Canvases canvases = new Canvases();
    private final Comments comments = new Comments();
    private final CanvasCommentService service = new CanvasCommentService(canvases, comments,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void createStoresAnOpenCommentStampedWithTheClock() {
        canvases.store(CANVAS_ID);

        CanvasComment comment = service.create(CANVAS_ID, NODE_ID, "author", "hello");

        assertEquals(CANVAS_ID, comment.canvasId());
        assertEquals(NODE_ID, comment.nodeId());
        assertNull(comment.parentId());
        assertEquals(CanvasCommentStatus.OPEN, comment.status());
        assertEquals(NOW, comment.createdAt());
        assertEquals(Optional.of(comment), comments.findById(CANVAS_ID, comment.commentId()));
    }

    @Test
    void createRejectsAnUnknownCanvas() {
        assertEquals(CanvasErrorCode.CANVAS_NOT_FOUND,
                assertThrows(BizException.class, () -> service.create(CANVAS_ID, null, "author", "hello"))
                        .errorCode());
    }

    @Test
    void replyInheritsTheNodeAndParentOfTheRootComment() {
        canvases.store(CANVAS_ID);
        CanvasComment root = service.create(CANVAS_ID, NODE_ID, "author", "hello");

        CanvasComment reply = service.reply(CANVAS_ID, root.commentId(), "reviewer", "agreed");

        assertEquals(NODE_ID, reply.nodeId());
        assertEquals(root.commentId(), reply.parentId());
        assertNotNull(reply.commentId());
        assertEquals(2, comments.count());
    }

    @Test
    void replyRejectsAnUnknownParent() {
        canvases.store(CANVAS_ID);

        assertEquals(CommunalErrorCode.NOT_FOUND, assertThrows(BizException.class,
                () -> service.reply(CANVAS_ID, Id.generate(), "reviewer", "agreed")).errorCode());
    }

    @Test
    void listFiltersAndPaginatesByNewestFirst() {
        canvases.store(CANVAS_ID);
        CanvasComment first = service.create(CANVAS_ID, NODE_ID, "author", "first");
        CanvasComment second = service.create(CANVAS_ID, null, "author", "second");

        PageResponse<CanvasComment> all = service.list(CANVAS_ID, null, null, PageRequest.of(0, 10));
        PageResponse<CanvasComment> onNode = service.list(CANVAS_ID, NODE_ID, null, PageRequest.of(0, 10));
        PageResponse<CanvasComment> firstPage = service.list(CANVAS_ID, null, null, PageRequest.of(0, 1));

        assertEquals(List.of(second, first), all.items());
        assertEquals(2, all.total());
        assertEquals(List.of(first), onNode.items());
        assertEquals(1, firstPage.items().size());
        assertTrue(firstPage.hasNext());
    }

    @Test
    void resolveIsIdempotentAndStampsTheUpdate() {
        canvases.store(CANVAS_ID);
        CanvasComment comment = service.create(CANVAS_ID, null, "author", "hello");

        CanvasComment resolved = service.resolve(CANVAS_ID, comment.commentId());
        CanvasComment again = service.resolve(CANVAS_ID, comment.commentId());

        assertEquals(CanvasCommentStatus.RESOLVED, resolved.status());
        assertEquals(CanvasCommentStatus.RESOLVED, again.status());
        assertEquals(1, comments.updateCalls);
        assertEquals(CanvasCommentStatus.RESOLVED,
                comments.findById(CANVAS_ID, comment.commentId()).orElseThrow().status());
    }

    @Test
    void resolveAndDeleteRejectUnknownComments() {
        canvases.store(CANVAS_ID);

        assertEquals(CommunalErrorCode.NOT_FOUND, assertThrows(BizException.class,
                () -> service.resolve(CANVAS_ID, Id.generate())).errorCode());
        assertEquals(CommunalErrorCode.NOT_FOUND, assertThrows(BizException.class,
                () -> service.delete(CANVAS_ID, Id.generate())).errorCode());
    }

    @Test
    void deleteRemovesTheComment() {
        canvases.store(CANVAS_ID);
        CanvasComment comment = service.create(CANVAS_ID, null, "author", "hello");

        service.delete(CANVAS_ID, comment.commentId());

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
        private int updateCalls;

        @Override
        public void save(CanvasComment comment) {
            stored.add(0, comment);
        }

        @Override
        public Optional<CanvasComment> findById(Id canvasId, Id commentId) {
            return stored.stream()
                    .filter(comment -> comment.commentId().equals(commentId))
                    .findFirst();
        }

        @Override
        public List<CanvasComment> findByCanvas(Id canvasId, Id nodeId, CanvasCommentStatus status, int limit,
                                                int offset) {
            List<CanvasComment> filtered = stored.stream()
                    .filter(comment -> nodeId == null || nodeId.equals(comment.nodeId()))
                    .filter(comment -> status == null || status == comment.status())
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
            updateCalls++;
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

        long count() {
            return stored.size();
        }
    }
}
