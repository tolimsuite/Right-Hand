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

class RedisStreamTaskReclaimerTest {

    private static final String STREAM = "right-hand:tasks";
    private static final String GROUP = "right-hand-task-workers";
    private static final String CONSUMER = "recovery-1";
    private static final Duration MIN_IDLE = Duration.ofMinutes(10);

    private final FakeStreamGateway gateway = new FakeStreamGateway();
    private final RedisStreamTaskReclaimer reclaimer = new RedisStreamTaskReclaimer(gateway, STREAM, GROUP, CONSUMER);

    @Test
    void reclaimEnsuresGroupAndMapsStaleRecords() {
        Id first = Id.generate();
        Id second = Id.generate();
        gateway.stale = List.of(
                new StreamGateway.StreamMessage("1700000000000-0", Map.of("taskId", first.value())),
                new StreamGateway.StreamMessage("1700000000000-1", Map.of("taskId", second.value())));

        List<TaskMessage> reclaimed = reclaimer.reclaimStale(MIN_IDLE, 25);

        assertEquals(List.of(new TaskMessage("1700000000000-0", first), new TaskMessage("1700000000000-1", second)),
                reclaimed);
        assertEquals(List.of(STREAM + "/" + GROUP), gateway.ensuredGroups);
        assertEquals(MIN_IDLE, gateway.reclaimMinIdle);
        assertEquals(25, gateway.reclaimCount);
        assertEquals(CONSUMER, gateway.reclaimConsumer);
    }

    @Test
    void reclaimReturnsNoMessagesWhenNothingIsStale() {
        assertTrue(reclaimer.reclaimStale(MIN_IDLE, 25).isEmpty());
    }

    @Test
    void reclaimRejectsMalformedRecords() {
        gateway.stale = List.of(new StreamGateway.StreamMessage("1700000000000-0", Map.of()));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> reclaimer.reclaimStale(MIN_IDLE, 25)).errorCode());
    }

    @Test
    void reclaimRejectsInvalidArguments() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> reclaimer.reclaimStale(Duration.ofSeconds(-1), 25))
                        .errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> reclaimer.reclaimStale(MIN_IDLE, 0)).errorCode());
    }

    @Test
    void acknowledgePassesTheReceiptHandle() {
        reclaimer.acknowledge(new TaskMessage("1700000000000-2", Id.generate()));

        assertEquals("1700000000000-2", gateway.acknowledgedReceipt);
    }

    @Test
    void rejectsInvalidConfiguration() {
        assertThrows(BizException.class, () -> new RedisStreamTaskReclaimer(null, STREAM, GROUP, CONSUMER));
        assertThrows(BizException.class, () -> new RedisStreamTaskReclaimer(gateway, " ", GROUP, CONSUMER));
        assertThrows(BizException.class, () -> new RedisStreamTaskReclaimer(gateway, STREAM, " ", CONSUMER));
        assertThrows(BizException.class, () -> new RedisStreamTaskReclaimer(gateway, STREAM, GROUP, " "));
    }

    private static final class FakeStreamGateway implements StreamGateway {

        private final List<String> ensuredGroups = new ArrayList<>();
        private List<StreamMessage> stale = List.of();
        private Duration reclaimMinIdle;
        private int reclaimCount;
        private String reclaimConsumer;
        private String acknowledgedReceipt;

        @Override
        public void ensureGroup(String stream, String group) {
            ensuredGroups.add(stream + "/" + group);
        }

        @Override
        public String append(String stream, Map<String, String> fields) {
            throw new AssertionError("reclaim must not append");
        }

        @Override
        public Optional<StreamMessage> readOne(String stream, String group, String consumer, Duration block) {
            throw new AssertionError("reclaim must not read new messages");
        }

        @Override
        public List<StreamMessage> reclaim(String stream, String group, String consumer, Duration minIdle,
                                           int count) {
            reclaimMinIdle = minIdle;
            reclaimCount = count;
            reclaimConsumer = consumer;
            return stale;
        }

        @Override
        public void acknowledge(String stream, String group, String receiptHandle) {
            acknowledgedReceipt = receiptHandle;
        }
    }
}
