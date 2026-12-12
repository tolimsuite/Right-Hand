package cn.tolim.righthand.sse.event;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;

public record TaskStatusData(Id taskId, TaskStatus status, Instant at) {

    public TaskStatusData {
        Validate.notNull(taskId, "taskId");
        Validate.notNull(status, "status");
        Validate.notNull(at, "at");
    }
}
