package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TaskRepository {

    Optional<Task> findById(Id taskId);

    // Ported from novanova (MIT): one active task per entry source, mapped here to the canvas partition.
    List<Task> findActiveByCanvas(Id canvasId);

    default List<Task> findActiveByCanvases(Collection<Id> canvasIds) {
        return canvasIds.stream()
                .flatMap(canvasId -> findActiveByCanvas(canvasId).stream())
                .toList();
    }

    // Finds the non-terminal task created for the same request fingerprint, the replay fence of submissions.
    default Optional<Task> findActiveByRequestHash(Id canvasId, String requestHash) {
        return Optional.empty();
    }

    PageResponse<Task> search(TaskSearchCriteria criteria, PageRequest page);

    TaskStatusSummary summarize(Id canvasId);

    void save(Task task);

    // Persists the content fingerprint of a request; storage adapters index it for the replay lookup.
    default void recordRequestHash(Id taskId, String requestHash) {
    }

    // Cancels the task only while it is still non-terminal; false when a terminal status already won.
    default boolean cancelIfActive(Id taskId) {
        Optional<Task> found = findById(taskId);
        if (found.isEmpty() || isTerminal(found.get().status())) {
            return false;
        }
        save(found.get().withStatus(TaskStatus.CANCELLED));
        return true;
    }

    // Completes the task only while it is still RUNNING; false when a cancellation won the transition.
    default boolean completeIfRunning(Task task) {
        Optional<Task> found = findById(task.taskId());
        if (found.isEmpty() || found.get().status() != TaskStatus.RUNNING) {
            return false;
        }
        save(task);
        return true;
    }

    private static boolean isTerminal(TaskStatus status) {
        return status == TaskStatus.SUCCEEDED || status == TaskStatus.FAILED || status == TaskStatus.CANCELLED;
    }
}
