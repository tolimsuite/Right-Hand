package cn.tolim.righthand.sse;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;

import java.time.Instant;
import java.util.List;

public final class SseTaskProgressPublisher implements TaskProgressPublisher {

    private final SseEventStore store;

    public SseTaskProgressPublisher(SseEventStore store) {
        this.store = Validate.notNull(store, "store");
    }

    @Override
    public void status(Id taskId, TaskStatus status) {
        store.append(taskId, SseEventType.TASK_STATUS, new TaskStatusData(taskId, status, Instant.now()));
    }

    @Override
    public void progress(Id taskId, double percent, String message) {
        store.append(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, percent, message));
    }

    @Override
    public void result(Id taskId, List<Operation> operations) {
        store.append(taskId, SseEventType.TASK_RESULT, new TaskResultData(taskId, operations));
    }

    @Override
    public void error(Id taskId, String code, String message) {
        store.append(taskId, SseEventType.TASK_ERROR, new TaskErrorData(taskId, code, message));
    }

    public SseEvent snapshot(Id taskId, TaskStatus status, Double percent) {
        return store.append(taskId, SseEventType.TASK_SNAPSHOT,
                new TaskSnapshotData(taskId, status, percent, Instant.now()));
    }
}
