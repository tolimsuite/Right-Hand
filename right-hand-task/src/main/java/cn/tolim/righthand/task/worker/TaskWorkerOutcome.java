package cn.tolim.righthand.task.worker;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Duration;

public record TaskWorkerOutcome(State state, Id taskId, Duration retryDelay) {

    public enum State {
        SUCCEEDED,
        APPROVAL_PENDING,
        RETRY_SCHEDULED,
        FAILED,
        CANCELLED
    }

    public TaskWorkerOutcome {
        Validate.notNull(state, "state");
        Validate.notNull(taskId, "taskId");
        Validate.isTrue((state == State.RETRY_SCHEDULED) == (retryDelay != null),
                CommunalErrorCode.INVALID_ARGUMENT, "retryDelay");
    }
}
