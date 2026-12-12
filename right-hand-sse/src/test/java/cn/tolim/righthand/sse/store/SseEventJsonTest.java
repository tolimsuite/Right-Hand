package cn.tolim.righthand.sse.store;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationTarget;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import cn.tolim.righthand.sse.event.SseEvent;
import cn.tolim.righthand.sse.event.SseEventType;
import cn.tolim.righthand.sse.event.TaskDeltaData;
import cn.tolim.righthand.sse.event.TaskErrorData;
import cn.tolim.righthand.sse.event.TaskProgressData;
import cn.tolim.righthand.sse.event.TaskResultData;
import cn.tolim.righthand.sse.event.TaskSnapshotData;
import cn.tolim.righthand.sse.event.TaskStatusData;

class SseEventJsonTest {

    private static final Instant AT = Instant.parse("2026-01-02T03:04:05.123456Z");

    private final SseEventJson json = new SseEventJson(new ObjectMapper());
    private final ObjectMapper plain = new ObjectMapper();

    @Test
    void writesEnvelopeAndDataWithContractWireCodes() throws Exception {
        Id taskId = Id.generate();
        SseEvent event = new SseEvent(3, taskId, SseEventType.TASK_STATUS,
                new TaskStatusData(taskId, TaskStatus.RUNNING, AT), AT);

        JsonNode node = plain.readTree(json.toJson(event));

        assertEquals(3L, node.get("seq").asLong());
        assertEquals(taskId.value(), node.get("taskId").asText());
        assertEquals("task.status", node.get("type").asText());
        assertEquals("2026-01-02T03:04:05.123456Z", node.get("at").asText());
        assertEquals(taskId.value(), node.get("data").get("taskId").asText());
        assertEquals("RUNNING", node.get("data").get("status").asText());
        assertEquals("2026-01-02T03:04:05.123456Z", node.get("data").get("at").asText());
    }

    @Test
    void roundTripsEnvelopeFieldsThroughJson() {
        Id taskId = Id.generate();
        SseEvent event = new SseEvent(9, taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 42.5, "working"), AT);

        SseEvent read = json.fromJson(json.toJson(event));

        assertEquals(event.seq(), read.seq());
        assertEquals(event.taskId(), read.taskId());
        assertEquals(event.type(), read.type());
        assertEquals(event.at(), read.at());
        assertEquals(event.data(), read.data());
    }

    @Test
    void replayRestoresTheTypedPayloadOfEveryEventType() {
        Id taskId = Id.generate();
        List<SseEvent> events = List.of(
                new SseEvent(1, taskId, SseEventType.TASK_SNAPSHOT,
                        new TaskSnapshotData(taskId, TaskStatus.RUNNING, 20.0, AT), AT),
                new SseEvent(2, taskId, SseEventType.TASK_STATUS,
                        new TaskStatusData(taskId, TaskStatus.CANCELLED, AT), AT),
                new SseEvent(3, taskId, SseEventType.TASK_PROGRESS,
                        new TaskProgressData(taskId, 42.5, "working"), AT),
                new SseEvent(4, taskId, SseEventType.TASK_DELTA,
                        new TaskDeltaData(taskId, "plan", "drafting"), AT),
                new SseEvent(5, taskId, SseEventType.TASK_RESULT,
                        new TaskResultData(taskId, List.of(operation(taskId))), AT),
                new SseEvent(6, taskId, SseEventType.TASK_ERROR,
                        new TaskErrorData(taskId, "AGENT_FAILED", "model timeout"), AT));

        for (SseEvent event : events) {
            SseEvent read = json.fromJson(json.toJson(event));
            assertEquals(event.type(), read.type(), event.type().code());
            assertEquals(event.data().getClass(), read.data().getClass(), event.type().code());
            assertEquals(event.data(), read.data(), event.type().code());
        }
    }

    @Test
    void replayKeepsATerminalStatusDetectable() {
        Id taskId = Id.generate();
        SseEvent event = new SseEvent(1, taskId, SseEventType.TASK_STATUS,
                new TaskStatusData(taskId, TaskStatus.SUCCEEDED, AT), AT);

        SseEvent read = json.fromJson(json.toJson(event));

        TaskStatusData data = assertInstanceOf(TaskStatusData.class, read.data());
        assertEquals(TaskStatus.SUCCEEDED, data.status());
    }

    @Test
    void serializesOperationsThroughTheirDomainAnnotations() throws Exception {
        Id taskId = Id.generate();
        Operation operation = operation(taskId);
        SseEvent event = new SseEvent(1, taskId, SseEventType.TASK_RESULT,
                new TaskResultData(taskId, List.of(operation)), AT);

        JsonNode written = plain.readTree(json.toJson(event)).get("data").get("operations").get(0);

        assertEquals(operation.operationId().value(), written.get("operationId").asText());
        assertEquals(taskId.value(), written.get("taskId").asText());
        assertEquals("canvas.add", written.get("type").asText());
        assertEquals("mutation-0001", written.get("idempotencyKey").asText());
        assertEquals(3L, written.get("canvasVersion").asLong());
        assertEquals("node-1", written.get("params").get("nodeId").asText());
    }

    @Test
    void rejectsMalformedJson() {
        assertEquals(CommunalErrorCode.INTERNAL_ERROR,
                assertThrows(BizException.class, () -> json.fromJson("{")).errorCode());
    }

    private static Operation operation(Id taskId) {
        return new Operation(Id.generate(), taskId, "canvas.add",
                new OperationTarget(Id.generate(), null), Map.of("nodeId", "node-1"),
                null, new MutationId("mutation-0001"), 3);
    }
}
