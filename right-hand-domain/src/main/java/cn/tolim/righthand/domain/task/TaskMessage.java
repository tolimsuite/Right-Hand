package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

public record TaskMessage(String receiptHandle, Id taskId) {

    public TaskMessage {
        Validate.notBlank(receiptHandle, "receiptHandle");
        Validate.notNull(taskId, "taskId");
    }
}
