package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CanvasCodecTest {

    private final CanvasCodec codec = new CanvasCodec(new ObjectMapper());

    private static Canvas canvas() {
        Id first = Id.generate();
        Id second = Id.generate();
        CanvasNode node = new CanvasNode(first, "text", 1, 2, 120, 40, Map.of("content", "hello"));
        CanvasNode target = new CanvasNode(second, "image", 5, 6, 80, 80, Map.of());
        CanvasEdge edge = new CanvasEdge(Id.generate(), first, second, "connects", Map.of("label", "a"));
        return new Canvas(Id.generate(), 3, List.of(node, target), List.of(edge));
    }

    @Test
    void roundTripsNodesAndEdges() {
        Canvas canvas = canvas();
        assertEquals(canvas.nodes(), codec.nodesFromJson(codec.nodesToJson(canvas)));
        assertEquals(canvas.edges(), codec.edgesFromJson(codec.edgesToJson(canvas)));
    }

    @Test
    void parsesEmptyArrays() {
        assertTrue(codec.nodesFromJson("[]").isEmpty());
        assertTrue(codec.edgesFromJson("[]").isEmpty());
    }

    @Test
    void rejectsMalformedJson() {
        assertEquals(CommunalErrorCode.INTERNAL_ERROR,
                assertThrows(BizException.class, () -> codec.nodesFromJson("{bad")).errorCode());
    }
}
