package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CanvasTest {

    private static final Id NODE_A = Id.generate();
    private static final Id NODE_B = Id.generate();

    private static CanvasNode node(Id id, String type) {
        return new CanvasNode(id, type, 0, 0, 120, 40, Map.of());
    }

    @Test
    void buildsCanvasWithNodesAndEdges() {
        CanvasNode node = new CanvasNode(NODE_A, "text", 0, 0, 120, 40, Map.of("content", "hello"));
        CanvasEdge edge = new CanvasEdge(Id.generate(), NODE_A, NODE_B, "connects", Map.of());
        Canvas canvas = new Canvas(Id.generate(), 1, List.of(node, node(NODE_B, "image")), List.of(edge));
        assertEquals(2, canvas.nodes().size());
        assertEquals(1, canvas.edges().size());
        assertEquals("hello", canvas.nodes().get(0).data().get("content"));
    }

    @Test
    void rejectsDuplicateNodeIds() {
        CanvasNode first = new CanvasNode(NODE_A, "text", 0, 0, 10, 10, Map.of());
        CanvasNode duplicate = new CanvasNode(NODE_A, "image", 0, 0, 10, 10, Map.of());
        BizException exception = assertThrows(BizException.class,
                () -> new Canvas(Id.generate(), 0, List.of(first, duplicate), List.of()));
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void rejectsEdgesReferencingUnknownNodes() {
        CanvasEdge dangling = new CanvasEdge(Id.generate(), NODE_A, NODE_B, "connects", Map.of());
        BizException exception = assertThrows(BizException.class,
                () -> new Canvas(Id.generate(), 0, List.of(node(NODE_A, "text")), List.of(dangling)));
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void rejectsNegativeDimensionsAndVersion() {
        assertThrows(BizException.class, () -> new CanvasNode(NODE_A, "text", 0, 0, -1, 10, Map.of()));
        assertThrows(BizException.class,
                () -> new Canvas(Id.generate(), -1, List.of(), List.of()));
    }
}
