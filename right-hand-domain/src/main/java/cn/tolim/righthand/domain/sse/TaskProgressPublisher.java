package cn.tolim.righthand.domain.sse;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.task.AgentDeltaChannel;

import java.util.List;

public interface TaskProgressPublisher {

    void status(Id taskId, TaskStatus status);

    void progress(Id taskId, double percent, String message);

    void delta(Id taskId, AgentDeltaChannel channel, String delta);

    void result(Id taskId, List<Operation> operations);

    void error(Id taskId, String code, String message);
}
