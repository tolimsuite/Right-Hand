package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.domain.task.TaskSearchCriteria;
import cn.tolim.righthand.domain.task.TaskStatusSummary;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

final class InMemoryTaskRepository implements TaskRepository {

    private final Map<Id, Task> tasks = new ConcurrentHashMap<>();
    private final List<Task> savedTasks = new ArrayList<>();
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
    public PageResponse<Task> search(TaskSearchCriteria criteria, PageRequest page) {
        List<Task> matches = tasks.values().stream()
                .filter(task -> task.canvasId().equals(criteria.canvasId()))
                .filter(task -> criteria.statuses().isEmpty() || criteria.statuses().contains(task.status()))
                .filter(task -> criteria.providerId() == null || criteria.providerId().equals(task.providerId()))
                .filter(task -> criteria.modelId() == null || criteria.modelId().equals(task.modelId()))
                .sorted(Comparator.comparing(Task::createdAt).reversed())
                .toList();
        List<Task> items = matches.stream().skip(page.offset()).limit(page.size()).toList();
        return PageResponse.of(items, matches.size(), page);
    }

    @Override
    public TaskStatusSummary summarize(Id canvasId) {
        List<Task> matches = tasks.values().stream()
                .filter(task -> canvasId == null || task.canvasId().equals(canvasId))
                .toList();
        return new TaskStatusSummary(count(matches, TaskStatus.PENDING), count(matches, TaskStatus.RUNNING),
                count(matches, TaskStatus.RETRYING), count(matches, TaskStatus.SUCCEEDED),
                count(matches, TaskStatus.FAILED), count(matches, TaskStatus.CANCELLED), matches.size());
    }

    @Override
    public void save(Task task) {
        saved = task;
        tasks.put(task.taskId(), task);
        savedTasks.add(task);
    }

    Task saved() {
        return saved;
    }

    List<Task> savedTasks() {
        return List.copyOf(savedTasks);
    }

    private static long count(List<Task> tasks, TaskStatus status) {
        return tasks.stream().filter(task -> task.status() == status).count();
    }

    private static boolean isTerminal(TaskStatus status) {
        return status == TaskStatus.SUCCEEDED || status == TaskStatus.FAILED;
    }
}
