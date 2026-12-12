package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TaskRepositoryTest {

    @Test
    void findActiveByCanvasesFallsBackToThePerCanvasLookup() {
        Id firstCanvas = Id.generate();
        Id secondCanvas = Id.generate();
        Task active = new Task(Id.generate(), firstCanvas, 1, "draw", "openai", "gpt-image-1", Map.of(),
                TaskStatus.RUNNING, null, null, 1, Instant.parse("2026-12-11T00:00:00Z"));
        ActiveTasks repository = new ActiveTasks(List.of(active));

        assertEquals(List.of(active), repository.findActiveByCanvases(List.of(firstCanvas, secondCanvas)));
        assertEquals(List.of(firstCanvas, secondCanvas), repository.lookups);
    }

    private static final class ActiveTasks implements TaskRepository {

        private final List<Task> tasks;
        private final List<Id> lookups = new ArrayList<>();

        private ActiveTasks(List<Task> tasks) {
            this.tasks = tasks;
        }

        @Override
        public Optional<Task> findById(Id taskId) {
            throw new AssertionError("findById must not be called");
        }

        @Override
        public List<Task> findActiveByCanvas(Id canvasId) {
            lookups.add(canvasId);
            return tasks.stream().filter(task -> task.canvasId().equals(canvasId)).toList();
        }

        @Override
        public PageResponse<Task> search(TaskSearchCriteria criteria, PageRequest page) {
            throw new AssertionError("search must not be called");
        }

        @Override
        public TaskStatusSummary summarize(Id canvasId) {
            throw new AssertionError("summarize must not be called");
        }

        @Override
        public void save(Task task) {
            throw new AssertionError("save must not be called");
        }
    }
}
