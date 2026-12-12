package cn.tolim.righthand.task.worker;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.domain.task.Task;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskRequestHashTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final Id TASK_ID = Id.of("11111111-1111-1111-1111-111111111111");
    private static final Id CANVAS_ID = Id.of("22222222-2222-2222-2222-222222222222");

    @Test
    void hashesTheSameRequestToTheSameDigest() {
        String hash = TaskRequestHash.of(task(TASK_ID, CANVAS_ID, "draw", options("a", "b")));

        assertTrue(hash.matches("[0-9a-f]{64}"));
        assertEquals(hash, TaskRequestHash.of(task(TASK_ID, CANVAS_ID, "draw", options("a", "b"))));
    }

    @Test
    void ignoresTheOptionInsertionOrder() {
        Map<String, Object> first = new LinkedHashMap<>();
        first.put("model", "flux");
        first.put("steps", 30);
        Map<String, Object> second = new LinkedHashMap<>();
        second.put("steps", 30);
        second.put("model", "flux");

        assertEquals(TaskRequestHash.of(task(TASK_ID, CANVAS_ID, "draw", first)),
                TaskRequestHash.of(task(TASK_ID, CANVAS_ID, "draw", second)));
    }

    @Test
    void distinguishesDifferentPromptsOptionsAndTargets() {
        String base = TaskRequestHash.of(task(TASK_ID, CANVAS_ID, "draw", options("a", "b")));

        assertNotEquals(base, TaskRequestHash.of(task(TASK_ID, CANVAS_ID, "paint", options("a", "b"))));
        assertNotEquals(base, TaskRequestHash.of(task(TASK_ID, CANVAS_ID, "draw", options("a", "c"))));
        assertNotEquals(base, TaskRequestHash.of(task(TASK_ID, Id.generate(), "draw", options("a", "b"))));
        assertNotEquals(base, TaskRequestHash.of(new Task(TASK_ID, CANVAS_ID, 2, "draw", null, null,
                options("a", "b"), TaskStatus.PENDING, null, null, 0, CREATED_AT)));
    }

    @Test
    void ignoresTheTaskIdentitySoAnIdenticalRequestHashesEqually() {
        String base = TaskRequestHash.of(task(TASK_ID, CANVAS_ID, "draw", options("a", "b")));

        assertEquals(base, TaskRequestHash.of(task(Id.generate(), CANVAS_ID, "draw", options("a", "b"))));
    }

    @Test
    void distinguishesTheRequestedProviderAndModel() {
        String base = TaskRequestHash.of(new Task(TASK_ID, CANVAS_ID, 1, "draw", "openai", "gpt-image-1",
                options("a", "b"), TaskStatus.PENDING, null, null, 0, CREATED_AT));

        assertNotEquals(base, TaskRequestHash.of(new Task(TASK_ID, CANVAS_ID, 1, "draw", "other", "gpt-image-1",
                options("a", "b"), TaskStatus.PENDING, null, null, 0, CREATED_AT)));
        assertNotEquals(base, TaskRequestHash.of(new Task(TASK_ID, CANVAS_ID, 1, "draw", "openai", "other",
                options("a", "b"), TaskStatus.PENDING, null, null, 0, CREATED_AT)));
    }

    @Test
    void canonicalizesNestedMapsAndLists() {
        Map<String, Object> nested = Map.of("filters", List.of("soft", "warm"), "size", Map.of("w", 1, "h", 2));
        Map<String, Object> reordered = new LinkedHashMap<>();
        reordered.put("size", new LinkedHashMap<>(Map.of("h", 2, "w", 1)));
        reordered.put("filters", List.of("soft", "warm"));

        assertEquals(TaskRequestHash.of(task(TASK_ID, CANVAS_ID, "draw", nested)),
                TaskRequestHash.of(task(TASK_ID, CANVAS_ID, "draw", reordered)));
        assertNotEquals(TaskRequestHash.of(task(TASK_ID, CANVAS_ID, "draw", nested)),
                TaskRequestHash.of(task(TASK_ID, CANVAS_ID, "draw", Map.of("filters", List.of("warm", "soft"),
                        "size", Map.of("w", 1, "h", 2)))));
    }

    private static Map<String, Object> options(String first, String second) {
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("model", first);
        options.put("style", second);
        return options;
    }

    private static Task task(Id taskId, Id canvasId, String prompt, Map<String, Object> options) {
        return new Task(taskId, canvasId, 1, prompt, null, null, options, TaskStatus.PENDING, null, null, 0,
                CREATED_AT);
    }
}
