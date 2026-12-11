package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskRepository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

final class InMemoryTaskRepository implements TaskRepository {

    private final Map<Id, Task> tasks = new ConcurrentHashMap<>();
    private Task saved;

    @Override
    public Optional<Task> findById(Id taskId) {
        return Optional.ofNullable(tasks.get(taskId));
    }

    @Override
    public List<Task> findActiveByCanvas(Id canvasId) {
        return tasks.values().stream()
                .filter(task -> task.canvasId().equals(canvasId) && !isTerminal(task.status()))
                .toList();
    }

    @Override
    public void save(Task task) {
        saved = task;
        tasks.put(task.taskId(), task);
    }

    Task saved() {
        return saved;
    }

    private static boolean isTerminal(TaskStatus status) {
        return status == TaskStatus.SUCCEEDED || status == TaskStatus.FAILED;
    }
}
