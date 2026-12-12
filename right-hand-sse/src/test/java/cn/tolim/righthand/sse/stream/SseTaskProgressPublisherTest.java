package cn.tolim.righthand.sse.stream;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationTarget;
import cn.tolim.righthand.domain.task.AgentDeltaChannel;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.tolim.righthand.sse.event.SseEvent;
import cn.tolim.righthand.sse.event.SseEventType;
import cn.tolim.righthand.sse.event.TaskDeltaData;
import cn.tolim.righthand.sse.event.TaskErrorData;
import cn.tolim.righthand.sse.event.TaskProgressData;
import cn.tolim.righthand.sse.event.TaskResultData;
import cn.tolim.righthand.sse.event.TaskSnapshotData;
import cn.tolim.righthand.sse.event.TaskStatusData;
import cn.tolim.righthand.sse.store.InMemorySseEventStore;

class SseTaskProgressPublisherTest {

    private final InMemorySseEventStore store = new InMemorySseEventStore();
    private final SseBroadcastService broadcastService = new SseBroadcastService(store,
            new SseEmitterRegistry(new ObjectMapper()));
    private final SseTaskProgressPublisher publisher = new SseTaskProgressPublisher(broadcastService);

    @Test
    void statusAppendsAStatusEvent() {
        Id taskId = Id.generate();

        publisher.status(taskId, TaskStatus.RUNNING);

        SseEvent event = onlyEvent(taskId);
        assertEquals(SseEventType.TASK_STATUS, event.type());
        TaskStatusData data = (TaskStatusData) event.data();
        assertEquals(taskId, data.taskId());
        assertEquals(TaskStatus.RUNNING, data.status());
        assertNotNull(data.at());
    }

    @Test
    void progressAppendsAProgressEvent() {
        Id taskId = Id.generate();

        publisher.progress(taskId, 42.5, "halfway");

        SseEvent event = onlyEvent(taskId);
        assertEquals(SseEventType.TASK_PROGRESS, event.type());
        TaskProgressData data = (TaskProgressData) event.data();
        assertEquals(taskId, data.taskId());
        assertEquals(42.5, data.percent());
        assertEquals("halfway", data.message());
    }

    @Test
    void progressAcceptsTheContractBoundaries() {
        Id taskId = Id.generate();

        publisher.progress(taskId, 0, "start");
        publisher.progress(taskId, 100, "done");

        List<SseEvent> events = store.after(taskId, 0);
        assertEquals(0.0, ((TaskProgressData) events.get(0).data()).percent());
        assertEquals(100.0, ((TaskProgressData) events.get(1).data()).percent());
    }

    @Test
    void progressRejectsPercentOutsideTheContractRange() {
        Id taskId = Id.generate();

        for (double invalid : new double[]{-1, 100.5, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                    () -> publisher.progress(taskId, invalid, "out of range")).errorCode());
        }
        assertTrue(store.after(taskId, 0).isEmpty());
    }

    @Test
    void deltaAppendsADeltaEvent() {
        Id taskId = Id.generate();

        publisher.delta(taskId, AgentDeltaChannel.TEXT, "hello");

        SseEvent event = onlyEvent(taskId);
        assertEquals(SseEventType.TASK_DELTA, event.type());
        TaskDeltaData data = (TaskDeltaData) event.data();
        assertEquals(taskId, data.taskId());
        assertEquals("text", data.channel());
        assertEquals("hello", data.delta());
    }

    @Test
    void deltaRejectsAnEmptyDelta() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> publisher.delta(Id.generate(), AgentDeltaChannel.TEXT, "")).errorCode());
    }

    @Test
    void deltaCarriesThePlanChannel() {
        Id taskId = Id.generate();

        publisher.delta(taskId, AgentDeltaChannel.PLAN, "planning");

        TaskDeltaData data = (TaskDeltaData) onlyEvent(taskId).data();
        assertEquals("plan", data.channel());
        assertEquals("planning", data.delta());
    }

    @Test
    void resultAppendsAResultEventCarryingOperations() {
        Id taskId = Id.generate();
        List<Operation> operations = List.of(operation(taskId));

        publisher.result(taskId, operations);

        SseEvent event = onlyEvent(taskId);
        assertEquals(SseEventType.TASK_RESULT, event.type());
        TaskResultData data = (TaskResultData) event.data();
        assertEquals(taskId, data.taskId());
        assertEquals(operations, data.operations());
    }

    @Test
    void resultRejectsAMissingOperationList() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> publisher.result(Id.generate(), null)).errorCode());
    }

    @Test
    void errorAppendsAnErrorEvent() {
        Id taskId = Id.generate();

        publisher.error(taskId, "AGENT_FAILED", "model timeout");

        SseEvent event = onlyEvent(taskId);
        assertEquals(SseEventType.TASK_ERROR, event.type());
        TaskErrorData data = (TaskErrorData) event.data();
        assertEquals(taskId, data.taskId());
        assertEquals("AGENT_FAILED", data.code());
        assertEquals("model timeout", data.message());
    }

    @Test
    void snapshotAppendsASnapshotEvent() {
        Id taskId = Id.generate();

        SseEvent event = publisher.snapshot(taskId, TaskStatus.RUNNING, 30.0);

        assertEquals(SseEventType.TASK_SNAPSHOT, event.type());
        TaskSnapshotData data = (TaskSnapshotData) event.data();
        assertEquals(taskId, data.taskId());
        assertEquals(TaskStatus.RUNNING, data.status());
        assertEquals(30.0, data.percent());
        assertNotNull(data.at());
    }

    @Test
    void snapshotAllowsAnUnknownPercent() {
        Id taskId = Id.generate();

        SseEvent event = publisher.snapshot(taskId, TaskStatus.PENDING, null);

        assertNull(((TaskSnapshotData) event.data()).percent());
    }

    @Test
    void snapshotRejectsPercentOutsideTheContractRange() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> publisher.snapshot(Id.generate(), TaskStatus.RUNNING, 101.0)).errorCode());
    }

    @Test
    void rejectsAMissingBroadcastService() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new SseTaskProgressPublisher(null)).errorCode());
    }

    private SseEvent onlyEvent(Id taskId) {
        List<SseEvent> events = store.after(taskId, 0);
        assertEquals(1, events.size());
        return events.get(0);
    }

    private static Operation operation(Id taskId) {
        return new Operation(Id.generate(), taskId, "canvas.add",
                new OperationTarget(Id.generate(), null), Map.of("nodeId", "node-1"),
                null, new MutationId("mutation-0001"), 3);
    }
}
