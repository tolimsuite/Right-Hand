package cn.tolim.righthand.sse.event;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

public record TaskErrorData(Id taskId, String code, String message) {

    public TaskErrorData {
        Validate.notNull(taskId, "taskId");
        Validate.notBlank(code, "code");
        Validate.notNull(message, "message");
    }
}
