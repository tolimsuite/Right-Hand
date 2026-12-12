package cn.tolim.righthand.sse.event;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;

public record TaskSnapshotData(Id taskId, TaskStatus status, Double percent, Instant at) {

    public TaskSnapshotData {
        Validate.notNull(taskId, "taskId");
        Validate.notNull(status, "status");
        Validate.notNull(at, "at");
        Validate.isTrue(percent == null || (Double.isFinite(percent) && percent >= 0 && percent <= 100),
                CommunalErrorCode.INVALID_ARGUMENT, "percent");
    }
}
