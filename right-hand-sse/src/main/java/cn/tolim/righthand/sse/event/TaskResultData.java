package cn.tolim.righthand.sse.event;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Operation;

import java.util.List;

public record TaskResultData(Id taskId, List<Operation> operations) {

    public TaskResultData {
        Validate.notNull(taskId, "taskId");
        Validate.notNull(operations, "operations");
        operations.forEach(operation -> Validate.notNull(operation, "operation"));
        operations = List.copyOf(operations);
    }
}
