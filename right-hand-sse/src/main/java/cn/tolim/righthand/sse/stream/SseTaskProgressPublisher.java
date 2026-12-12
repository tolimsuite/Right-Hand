package cn.tolim.righthand.sse.stream;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentDeltaChannel;

import java.time.Instant;
import java.util.List;
import cn.tolim.righthand.sse.event.SseEvent;
import cn.tolim.righthand.sse.event.SseEventType;
import cn.tolim.righthand.sse.event.TaskDeltaData;
import cn.tolim.righthand.sse.event.TaskErrorData;
import cn.tolim.righthand.sse.event.TaskProgressData;
import cn.tolim.righthand.sse.event.TaskResultData;
import cn.tolim.righthand.sse.event.TaskSnapshotData;
import cn.tolim.righthand.sse.event.TaskStatusData;

public final class SseTaskProgressPublisher implements TaskProgressPublisher {

    private final SseBroadcastService broadcastService;

    public SseTaskProgressPublisher(SseBroadcastService broadcastService) {
        this.broadcastService = Validate.notNull(broadcastService, "broadcastService");
    }

    @Override
    public void status(Id taskId, TaskStatus status) {
        broadcastService.appendAndBroadcast(taskId, SseEventType.TASK_STATUS,
                new TaskStatusData(taskId, status, Instant.now()));
    }

    @Override
    public void progress(Id taskId, double percent, String message) {
        broadcastService.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, percent, message));
    }

    @Override
    public void delta(Id taskId, AgentDeltaChannel channel, String delta) {
        broadcastService.appendAndBroadcast(taskId, SseEventType.TASK_DELTA,
                new TaskDeltaData(taskId, channel.wireValue(), delta));
    }

    @Override
    public void result(Id taskId, List<Operation> operations) {
        broadcastService.appendAndBroadcast(taskId, SseEventType.TASK_RESULT,
                new TaskResultData(taskId, operations));
    }

    @Override
    public void error(Id taskId, String code, String message) {
        broadcastService.appendAndBroadcast(taskId, SseEventType.TASK_ERROR,
                new TaskErrorData(taskId, code, message));
    }

    public SseEvent snapshot(Id taskId, TaskStatus status, Double percent) {
        return broadcastService.appendAndBroadcast(taskId, SseEventType.TASK_SNAPSHOT,
                new TaskSnapshotData(taskId, status, percent, Instant.now()));
    }
}
