package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface TaskRepository {

    Optional<Task> findById(Id taskId);

    // Ported from novanova (MIT): one active task per entry source, mapped here to the canvas partition.
    List<Task> findActiveByCanvas(Id canvasId);

    PageResponse<Task> search(Id canvasId, Set<TaskStatus> statuses, PageRequest page);

    void save(Task task);
}
