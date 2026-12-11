package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.id.Id;

import java.util.Optional;

public interface TaskRepository {

    Optional<Task> findById(Id taskId);

    void save(Task task);
}
