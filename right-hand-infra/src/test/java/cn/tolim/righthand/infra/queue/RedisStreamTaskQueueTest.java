package cn.tolim.righthand.infra.queue;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.task.TaskMessage;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RedisStreamTaskQueueTest {

    private static final String STREAM = "right-hand:tasks";
    private static final String GROUP = "task-workers";
    private static final String CONSUMER = "worker-1";

    private final FakeStreamGateway gateway = new FakeStreamGateway();

    private RedisStreamTaskQueue queue() {
        return new RedisStreamTaskQueue(gateway, STREAM, GROUP, CONSUMER, Duration.ofMillis(10));
    }

    @Test
    void enqueueEnsuresGroupAndAppendsTaskId() {
        Id taskId = Id.generate();
        queue().enqueue(taskId);
        assertEquals(List.of(STREAM + "/" + GROUP), gateway.ensuredGroups);
        assertEquals(taskId.value(), gateway.appendedFields.get("taskId"));
    }

    @Test
    void pollMapsRecordToTaskMessage() {
        Id taskId = Id.generate();
        gateway.next = new StreamGateway.StreamMessage("1700000000000-0", Map.of("taskId", taskId.value()));
        Optional<TaskMessage> polled = queue().poll();
        assertTrue(polled.isPresent());
        assertEquals("1700000000000-0", polled.get().receiptHandle());
        assertEquals(taskId, polled.get().taskId());
    }

    @Test
    void pollReturnsEmptyWithoutRecords() {
        assertTrue(queue().poll().isEmpty());
    }

    @Test
    void pollRejectsMalformedRecords() {
        gateway.next = new StreamGateway.StreamMessage("1700000000000-0", Map.of());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> queue().poll()).errorCode());
    }

    @Test
    void acknowledgePassesReceiptHandle() {
        queue().acknowledge(new TaskMessage("1700000000000-0", Id.generate()));
        assertEquals("1700000000000-0", gateway.acknowledgedReceipt);
    }

    @Test
    void rejectsInvalidConfiguration() {
        assertThrows(BizException.class,
                () -> new RedisStreamTaskQueue(gateway, " ", GROUP, CONSUMER, Duration.ofSeconds(1)));
        assertThrows(BizException.class,
                () -> new RedisStreamTaskQueue(gateway, STREAM, GROUP, CONSUMER, Duration.ofSeconds(-1)));
    }

    private static final class FakeStreamGateway implements StreamGateway {

        private final List<String> ensuredGroups = new ArrayList<>();
        private Map<String, String> appendedFields;
        private StreamMessage next;
        private String acknowledgedReceipt;

        @Override
        public void ensureGroup(String stream, String group) {
            ensuredGroups.add(stream + "/" + group);
        }

        @Override
        public String append(String stream, Map<String, String> fields) {
            appendedFields = fields;
            return "1-0";
        }

        @Override
        public Optional<StreamMessage> readOne(String stream, String group, String consumer, Duration block) {
            return Optional.ofNullable(next);
        }

        @Override
        public List<StreamMessage> reclaim(String stream, String group, String consumer, Duration minIdle,
                                           int count) {
            throw new AssertionError("queue must not reclaim");
        }

        @Override
        public void acknowledge(String stream, String group, String receiptHandle) {
            acknowledgedReceipt = receiptHandle;
        }
    }
}
