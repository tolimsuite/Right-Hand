package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskRepository;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
    public PageResponse<Task> search(Id canvasId, Set<TaskStatus> statuses, PageRequest page) {
        List<Task> matches = tasks.values().stream()
                .filter(task -> task.canvasId().equals(canvasId))
                .filter(task -> statuses.isEmpty() || statuses.contains(task.status()))
                .sorted(Comparator.comparing(Task::createdAt).reversed())
                .toList();
        List<Task> items = matches.stream().skip(page.offset()).limit(page.size()).toList();
        return PageResponse.of(items, matches.size(), page);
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
