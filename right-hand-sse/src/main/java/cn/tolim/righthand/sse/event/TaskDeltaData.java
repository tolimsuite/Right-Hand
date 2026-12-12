package cn.tolim.righthand.sse.event;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.task.AgentDeltaChannel;

public record TaskDeltaData(Id taskId, String channel, String delta) {

    public TaskDeltaData {
        Validate.notNull(taskId, "taskId");
        Validate.isTrue(AgentDeltaChannel.isWireValue(channel), CommunalErrorCode.INVALID_ARGUMENT, "channel");
        Validate.isTrue(delta != null && !delta.isEmpty(), CommunalErrorCode.INVALID_ARGUMENT, "delta");
    }
}
