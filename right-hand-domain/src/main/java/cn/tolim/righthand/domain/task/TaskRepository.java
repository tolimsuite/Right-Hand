package cn.tolim.righthand.domain.task;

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

    PageResponse<Task> search(TaskSearchCriteria criteria, PageRequest page);

    TaskStatusSummary summarize(Id canvasId);

    void save(Task task);
}
