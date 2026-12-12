package cn.tolim.righthand.canvas.snapshot;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class SnapshotHasherTest {

    private final SnapshotHasher hasher = new SnapshotHasher();

    @Test
    void hashesEmptyCanvasToKnownDigest() {
        Canvas canvas = new Canvas(Id.generate(), 0, List.of(), List.of());
        assertEquals("57501e5c6808b3e14852a4ea21dc7873abf9409032a06f9b740c973e83f62cf7",
                hasher.hash(canvas));
    }

    @Test
    void hashesNodeCanvasToKnownDigest() {
        CanvasNode node = new CanvasNode(Id.of("00000000-0000-0000-0000-000000000001"), "text",
                1, 2, 120, 40, Map.of("content", "hello"));
        Canvas canvas = new Canvas(Id.generate(), 3, List.of(node), List.of());
        assertEquals("f23df1f7f39ca565a41ad39a7e84f3bd8a4d9bbc6ad858ebbc398d960f0cec7e",
                hasher.hash(canvas));
    }

    @Test
    void ignoresDataMapInsertionOrder() {
        Map<String, Object> forward = new LinkedHashMap<>();
        forward.put("alpha", 1);
        forward.put("beta", 2);
        Map<String, Object> backward = new LinkedHashMap<>();
        backward.put("beta", 2);
        backward.put("alpha", 1);
        Id nodeId = Id.generate();
        Canvas first = new Canvas(Id.generate(), 1,
                List.of(new CanvasNode(nodeId, "text", 0, 0, 10, 10, forward)), List.of());
        Canvas second = new Canvas(Id.generate(), 1,
                List.of(new CanvasNode(nodeId, "text", 0, 0, 10, 10, backward)), List.of());
        assertEquals(hasher.hash(first), hasher.hash(second));
    }

    @Test
    void changesWhenNodeContentChanges() {
        Id nodeId = Id.generate();
        Canvas first = new Canvas(Id.generate(), 1,
                List.of(new CanvasNode(nodeId, "text", 0, 0, 10, 10, Map.of("content", "a"))), List.of());
        Canvas second = new Canvas(Id.generate(), 2,
                List.of(new CanvasNode(nodeId, "text", 0, 0, 10, 10, Map.of("content", "b"))), List.of());
        assertNotEquals(hasher.hash(first), hasher.hash(second));
    }

    @Test
    void ignoresCanvasIdentityAndVersion() {
        CanvasNode node = new CanvasNode(Id.generate(), "text", 0, 0, 10, 10, Map.of());
        Canvas first = new Canvas(Id.generate(), 1, List.of(node), List.of());
        Canvas second = new Canvas(Id.generate(), 9, List.of(node), List.of());
        assertEquals(hasher.hash(first), hasher.hash(second));
    }
}
