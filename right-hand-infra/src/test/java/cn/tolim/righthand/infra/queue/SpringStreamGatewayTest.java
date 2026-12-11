package cn.tolim.righthand.infra.queue;

import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.PendingMessage;
import org.springframework.data.redis.connection.stream.PendingMessages;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SpringStreamGatewayTest {

    private static final String STREAM = "right-hand:tasks";
    private static final String GROUP = "right-hand-task-workers";
    private static final String CONSUMER = "worker-1";
    private static final Duration MIN_IDLE = Duration.ofMinutes(10);

    private final StringRedisTemplate template = mock(StringRedisTemplate.class);
    private final StreamOperations<String, String, String> stream = streamOperations();
    private final SpringStreamGateway gateway = new SpringStreamGateway(template);

    @BeforeEach
    void stubStreamOperations() {
        doReturn(stream).when(template).opsForStream();
    }

    @Test
    void reclaimClaimsPendingRecordsIdlePastTheThreshold() {
        Id taskId = Id.generate();
        PendingMessage pending = new PendingMessage(RecordId.of("1700000000000-0"),
                Consumer.from(GROUP, "crashed-worker"), MIN_IDLE.plusSeconds(30), 2);
        when(stream.pending(eq(STREAM), eq(GROUP), any(), eq(20L), eq(MIN_IDLE)))
                .thenReturn(new PendingMessages(GROUP, List.of(pending)));
        MapRecord<String, String, String> record = MapRecord.create(STREAM, Map.of("taskId", taskId.value()))
                .withId(RecordId.of("1700000000000-0"));
        when(stream.claim(eq(STREAM), eq(GROUP), eq(CONSUMER), eq(MIN_IDLE), any(RecordId[].class)))
                .thenReturn(List.of(record));

        List<StreamGateway.StreamMessage> reclaimed = gateway.reclaim(STREAM, GROUP, CONSUMER, MIN_IDLE, 20);

        assertEquals(List.of(new StreamGateway.StreamMessage("1700000000000-0",
                Map.of("taskId", taskId.value()))), reclaimed);
        verify(stream).pending(STREAM, GROUP, Range.unbounded(), 20, MIN_IDLE);
    }

    @Test
    void reclaimClaimsNothingWithoutPendingRecords() {
        when(stream.pending(anyString(), anyString(), any(), anyLong(), any()))
                .thenReturn(new PendingMessages(GROUP, List.of()));

        assertEquals(List.of(), gateway.reclaim(STREAM, GROUP, CONSUMER, MIN_IDLE, 20));
        verify(stream, never()).claim(anyString(), anyString(), anyString(), any(), any(RecordId[].class));
    }

    @Test
    void reclaimClaimsNothingWhenThePendingViewIsUnavailable() {
        when(stream.pending(anyString(), anyString(), any(), anyLong(), any())).thenReturn(null);

        assertEquals(List.of(), gateway.reclaim(STREAM, GROUP, CONSUMER, MIN_IDLE, 20));
        verify(stream, never()).claim(anyString(), anyString(), anyString(), any(), any(RecordId[].class));
    }

    @SuppressWarnings("unchecked")
    private static StreamOperations<String, String, String> streamOperations() {
        return mock(StreamOperations.class);
    }
}
