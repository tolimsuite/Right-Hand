package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Operation;

import java.util.List;

public record AgentRunResult(boolean succeeded, List<Operation> operations, TaskFailure failure,
                             TaskCheckpoint checkpoint, boolean replayed) {

    public AgentRunResult {
        operations = List.copyOf(Validate.notNull(operations, "operations"));
        Validate.isTrue(succeeded == (failure == null),
                CommunalErrorCode.INVALID_ARGUMENT, "failure");
    }

    public static AgentRunResult succeeded(List<Operation> operations, TaskCheckpoint checkpoint,
                                           boolean replayed) {
        return new AgentRunResult(true, operations, null, checkpoint, replayed);
    }

    public static AgentRunResult failed(TaskFailure failure, TaskCheckpoint checkpoint) {
        return new AgentRunResult(false, List.of(), Validate.notNull(failure, "failure"), checkpoint, false);
    }
}
