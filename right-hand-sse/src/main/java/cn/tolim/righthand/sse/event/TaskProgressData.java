package cn.tolim.righthand.sse.event;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

public record TaskProgressData(Id taskId, double percent, String message) {

    public TaskProgressData {
        Validate.notNull(taskId, "taskId");
        Validate.isTrue(Double.isFinite(percent) && percent >= 0 && percent <= 100,
                CommunalErrorCode.INVALID_ARGUMENT, "percent");
    }
}
